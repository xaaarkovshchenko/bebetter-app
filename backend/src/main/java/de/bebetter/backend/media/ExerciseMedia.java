package de.bebetter.backend.media;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Übungs-GIFs aus der freien ExerciseDB (V1). Jede Katalogübung wird höchstens einmal gesucht,
 * das Ergebnis (auch "kein Treffer") steht in uebung_medien. Fehlt das Netz oder greift das
 * Rate-Limit, bleibt die App ohne Bilder voll nutzbar; der nächste Lauf versucht es erneut.
 */
@Component
public class ExerciseMedia {

    private static final Logger log = LoggerFactory.getLogger(ExerciseMedia.class);
    private static final long GAP_MILLIS = 300;
    private static final Set<String> EQUIPMENT_WORDS =
            Set.of("barbell", "dumbbell", "cable", "lever", "kettlebell", "sled", "band", "smith");
    static final double MIN_SCORE = 0.4;
    private static final int PAGE_SIZE = 25;
    private static final long RATE_LIMIT_PAUSE_MILLIS = 30_000;
    private static final int MAX_PAGES = 200;
    private static final int MAX_CANDIDATES = 5;

    private final JdbcTemplate jdbc;
    private final RestClient client;
    private final boolean enabled;
    private final Map<String, String> gifs = new ConcurrentHashMap<>();
    private final Map<String, List<String>> instructions = new ConcurrentHashMap<>();
    private InstructionTranslator translator;
    private volatile boolean storedChecked;
    private volatile boolean loaded;

    public ExerciseMedia(JdbcTemplate jdbc, RestClient.Builder builder,
                         @Value("${EXERCISE_MEDIA_URL:https://oss.exercisedb.dev/api/v1}") String baseUrl,
                         @Value("${exercise-media.enabled:true}") boolean enabled) {
        this.jdbc = jdbc;
        this.enabled = enabled;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = builder.clone().baseUrl(baseUrl).requestFactory(factory).build();
    }

    /** Übersetzt Anleitungen in die Sprache der Anfrage (optional, Tests laufen ohne). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setTranslator(InstructionTranslator translator) {
        this.translator = translator;
    }

    /** GIF-Adresse einer Katalogübung oder null. */
    public String gifUrl(String exerciseId) {
        if (!loaded) reload();
        return exerciseId == null ? null : gifs.get(exerciseId);
    }

    /** Ausführungsschritte einer Katalogübung (leer, wenn unbekannt). */
    public List<String> instructions(String exerciseId) {
        if (!loaded) reload();
        if (exerciseId == null) return List.of();
        List<String> english = instructions.getOrDefault(exerciseId, List.of());
        return translator == null ? english : translator.forRequest(exerciseId, english);
    }

    /**
     * Lädt alle gespeicherten Adressen in den Speicher. Über ein eigenes Flag statt
     * "Map ist leer": sonst blieben nach einem Lauf, der nur einzelne Übungen neu findet,
     * alle früher gespeicherten GIFs unsichtbar.
     */
    private synchronized void reload() {
        if (loaded) return;
        jdbc.query("select uebung_id, gif_url, anleitung from uebung_medien where gif_url is not null",
                rs -> {
                    gifs.put(rs.getString(1), rs.getString(2));
                    putInstructions(rs.getString(1), rs.getString(3));
                });
        loaded = true;
    }

    /**
     * Kurz nach dem Start und danach alle 10 Minuten: fehlende Übungen nachschlagen. Ein Lauf
     * ohne offene Übungen kostet nur eine Datenbankabfrage.
     */
    @Scheduled(initialDelay = 5_000, fixedDelay = 600_000)
    public void fetchMissing() {
        if (!enabled) return;
        reload();
        if (!storedChecked) {
            dropUnreachable();
            storedChecked = true;
        }
        List<Map<String, Object>> open = jdbc.queryForList("""
                select u.id, coalesce(u.medien_suche, u.name) as begriff from uebung u
                left join uebung_medien m on m.uebung_id = u.id
                where m.uebung_id is null
                   or (m.gif_url is null and m.geprueft_am < now() - interval '7 days')
                order by u.id""");
        List<Map<String, Object>> withoutSteps = jdbc.queryForList("""
                select uebung_id, exercisedb_id from uebung_medien
                where gif_url is not null and exercisedb_id is not null and anleitung is null""");
        if (open.isEmpty() && withoutSteps.isEmpty()) return;
        JsonNode catalog;
        try {
            catalog = loadCatalog();
        } catch (HttpClientErrorException.TooManyRequests ex) {
            log.info("ExerciseDB rate limit reached, exercise images follow later.");
            return;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return;
        } catch (RuntimeException ex) {
            log.info("Exercise images not loaded ({}). Retrying in 10 minutes.", ex.getMessage());
            return;
        }
        log.info("ExerciseDB catalog loaded: {} exercises.", catalog.size());
        Map<String, JsonNode> byExternalId = new java.util.HashMap<>();
        catalog.forEach(n -> byExternalId.put(n.path("exerciseId").asText(), n));
        for (var row : withoutSteps) {
            String id = (String) row.get("uebung_id");
            String steps = steps(byExternalId.get((String) row.get("exercisedb_id")));
            jdbc.update("update uebung_medien set anleitung = ? where uebung_id = ?", steps, id);
            putInstructions(id, steps);
        }
        int found = 0;
        for (var row : open) {
            String id = (String) row.get("id");
            JsonNode best = null;
            int tried = 0;
            // Manche ExerciseDB-Einträge verweisen auf ein GIF, das es nicht gibt (404):
            // dann den nächstbesten Treffer nehmen.
            for (JsonNode candidate : ranked((String) row.get("begriff"), catalog)) {
                if (tried++ >= MAX_CANDIDATES) break;
                if (reachable(candidate.path("gifUrl").asText())) {
                    best = candidate;
                    break;
                }
            }
            String gif = best == null ? null : best.path("gifUrl").asText(null);
            save(id, best == null ? null : best.path("exerciseId").asText(null), gif,
                    best == null ? null : steps(best));
            if (gif != null) found++;
        }
        if (!open.isEmpty())
            log.info("Exercise images: {} of {} looked up with a match.", found, open.size());
    }

    /**
     * Lädt die komplette Übungsliste seitenweise (25 je Seite) und gleicht lokal ab. Die
     * Suchschnittstelle der freien ExerciseDB bricht nach wenigen Aufrufen mit 503 ab,
     * die einfache Liste nicht.
     */
    private JsonNode loadCatalog() throws InterruptedException {
        ArrayNode all = JsonNodeFactory.instance.arrayNode();
        String cursor = null;
        for (int page = 0; page < MAX_PAGES; page++) {
            String next = cursor;
            JsonNode body = withRetry(() -> client.get()
                    .uri(u -> {
                        u.path("/exercises").queryParam("limit", PAGE_SIZE);
                        if (next != null) u.queryParam("after", next);
                        return u.build();
                    })
                    .retrieve().body(JsonNode.class));
            if (body == null) break;
            log.debug("ExerciseDB page {} loaded.", page + 1);
            body.path("data").forEach(all::add);
            JsonNode meta = body.path("meta");
            if (!meta.path("hasNextPage").asBoolean(false)) break;
            String following = meta.path("nextCursor").asText(null);
            if (following == null || following.equals(cursor)) break;
            cursor = following;
        }
        return all;
    }

    /**
     * Wiederholt einen Aufruf: bei 503/Netzfehler bis zu dreimal kurz danach, beim Rate-Limit
     * (429) bis zu fünfmal nach einer längeren Pause. Läuft im Hintergrund, blockiert also nichts.
     */
    private JsonNode withRetry(Supplier<JsonNode> call) throws InterruptedException {
        int errors = 0;
        int limits = 0;
        Thread.sleep(GAP_MILLIS);
        while (true) {
            try {
                return call.get();
            } catch (HttpClientErrorException.TooManyRequests ex) {
                if (++limits > 5) throw ex;
                Thread.sleep(RATE_LIMIT_PAUSE_MILLIS);
            } catch (HttpClientErrorException ex) {
                throw ex;
            } catch (RuntimeException ex) {
                if (++errors >= 3) throw ex;
                Thread.sleep(GAP_MILLIS * 3L * errors);
            }
        }
    }

    /** Einmal pro Start: gespeicherte GIF-Adressen prüfen, tote (404) neu suchen lassen. */
    private void dropUnreachable() {
        List<Map<String, Object>> stored = jdbc.queryForList(
                "select uebung_id, gif_url from uebung_medien where gif_url is not null");
        int dropped = 0;
        for (var row : stored) {
            String id = (String) row.get("uebung_id");
            String gif = (String) row.get("gif_url");
            if (Boolean.FALSE.equals(gifStatus(gif))) {
                jdbc.update("delete from uebung_medien where uebung_id = ?", id);
                gifs.remove(id);
                dropped++;
            }
        }
        if (dropped > 0) log.info("Exercise images: {} broken GIF links removed, searching again.", dropped);
    }

    private boolean reachable(String gif) {
        return !Boolean.FALSE.equals(gifStatus(gif));
    }

    /** true = GIF vorhanden, false = sicher nicht vorhanden (4xx), null = unklar (Netz). */
    private Boolean gifStatus(String gif) {
        if (gif == null || gif.isBlank()) return false;
        try {
            Thread.sleep(100);
            client.head().uri(URI.create(gif)).retrieve().toBodilessEntity();
            return true;
        } catch (HttpClientErrorException ex) {
            return ex.getStatusCode().value() == 429 ? null : false;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private void save(String id, String externalId, String gif, String steps) {
        jdbc.update("""
                insert into uebung_medien (uebung_id, exercisedb_id, gif_url, geprueft_am, anleitung)
                values (?, ?, ?, ?, ?)
                on conflict (uebung_id) do update set exercisedb_id = excluded.exercisedb_id,
                    gif_url = excluded.gif_url, geprueft_am = excluded.geprueft_am,
                    anleitung = excluded.anleitung""",
                id, externalId, gif, LocalDateTime.now(), steps);
        if (gif != null) gifs.put(id, gif);
        putInstructions(id, steps);
    }

    /** Schritte als Text mit Zeilenumbrüchen; "" wenn ExerciseDB keine liefert. */
    static String steps(JsonNode item) {
        if (item == null) return "";
        List<String> lines = new ArrayList<>();
        item.path("instructions").forEach(n -> {
            String line = n.asText("").replaceFirst("^Step:\\s*\\d+\\s*", "").trim();
            if (!line.isEmpty()) lines.add(line);
        });
        return String.join("\n", lines);
    }

    private void putInstructions(String id, String steps) {
        if (steps == null || steps.isBlank()) return;
        instructions.put(id, List.of(steps.split("\n")));
    }

    /** Bester Treffer: größte Wortüberdeckung, Geräte-Wörter des Suchbegriffs müssen vorkommen. */
    static JsonNode best(String term, JsonNode data) {
        List<JsonNode> ranked = ranked(term, data);
        return ranked.isEmpty() ? null : ranked.get(0);
    }

    /** Alle Treffer ab MIN_SCORE mit GIF, bester zuerst (bei Gleichstand Reihenfolge der Liste). */
    static List<JsonNode> ranked(String term, JsonNode data) {
        List<JsonNode> result = new ArrayList<>();
        if (data == null || !data.isArray()) return result;
        Map<JsonNode, Double> scores = new IdentityHashMap<>();
        for (JsonNode item : data) {
            double s = score(term, item.path("name").asText(""));
            if (s >= MIN_SCORE - 1e-9 && !item.path("gifUrl").asText("").isBlank()) {
                scores.put(item, s);
                result.add(item);
            }
        }
        result.sort(Comparator.comparingDouble((JsonNode n) -> scores.get(n)).reversed());
        return result;
    }

    static double score(String term, String name) {
        Set<String> a = words(term);
        Set<String> b = words(name);
        if (a.isEmpty() || b.isEmpty()) return 0;
        for (String w : a) if (EQUIPMENT_WORDS.contains(w) && !b.contains(w)) return 0;
        Set<String> both = new HashSet<>(a);
        both.retainAll(b);
        Set<String> all = new HashSet<>(a);
        all.addAll(b);
        return (double) both.size() / all.size();
    }

    private static Set<String> words(String text) {
        Set<String> result = new HashSet<>();
        Arrays.stream(text.toLowerCase().replace("-", " ").split("[^a-z0-9]+"))
                .filter(w -> !w.isBlank())
                .map(w -> w.endsWith("s") && w.length() > 3 && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w)
                .forEach(result::add);
        return result;
    }
}
