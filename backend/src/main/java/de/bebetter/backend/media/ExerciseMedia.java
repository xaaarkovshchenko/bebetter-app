package de.bebetter.backend.media;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
    private static final long GAP_MILLIS = 700;
    private static final Set<String> EQUIPMENT_WORDS =
            Set.of("barbell", "dumbbell", "cable", "lever", "kettlebell", "sled", "band", "smith");
    static final double MIN_SCORE = 0.4;

    private final JdbcTemplate jdbc;
    private final RestClient client;
    private final boolean enabled;
    private final Map<String, String> gifs = new ConcurrentHashMap<>();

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

    /** GIF-Adresse einer Katalogübung oder null. */
    public String gifUrl(String exerciseId) {
        if (gifs.isEmpty()) reload();
        return exerciseId == null ? null : gifs.get(exerciseId);
    }

    private void reload() {
        jdbc.query("select uebung_id, gif_url from uebung_medien where gif_url is not null",
                rs -> { gifs.put(rs.getString(1), rs.getString(2)); });
    }

    /** Kurz nach dem Start und danach stündlich: fehlende Übungen nachschlagen. */
    @Scheduled(initialDelay = 5_000, fixedDelay = 3_600_000)
    public void fetchMissing() {
        if (!enabled) return;
        List<Map<String, Object>> open = jdbc.queryForList("""
                select u.id, coalesce(u.medien_suche, u.name) as begriff from uebung u
                left join uebung_medien m on m.uebung_id = u.id
                where m.uebung_id is null
                   or (m.gif_url is null and m.geprueft_am < now() - interval '7 days')
                order by u.id""");
        int found = 0;
        for (var row : open) {
            String id = (String) row.get("id");
            String term = (String) row.get("begriff");
            try {
                Thread.sleep(GAP_MILLIS);
                JsonNode body = client.get()
                        .uri(u -> u.path("/exercises/search").queryParam("search", term)
                                .queryParam("threshold", 0.4).build())
                        .retrieve().body(JsonNode.class);
                JsonNode best = best(term, body == null ? null : body.get("data"));
                String gif = best == null ? null : best.path("gifUrl").asText(null);
                save(id, best == null ? null : best.path("exerciseId").asText(null), gif);
                if (gif != null) found++;
            } catch (HttpClientErrorException.TooManyRequests ex) {
                log.info("ExerciseDB rate limit reached, remaining exercise images follow later.");
                break;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException ex) {
                log.info("Exercise images not loaded ({}). Retrying later.", ex.getMessage());
                break;
            }
        }
        if (!open.isEmpty()) log.info("Exercise images: {} of {} looked up with a match.", found, open.size());
    }

    private void save(String id, String externalId, String gif) {
        jdbc.update("""
                insert into uebung_medien (uebung_id, exercisedb_id, gif_url, geprueft_am)
                values (?, ?, ?, ?)
                on conflict (uebung_id) do update set exercisedb_id = excluded.exercisedb_id,
                    gif_url = excluded.gif_url, geprueft_am = excluded.geprueft_am""",
                id, externalId, gif, LocalDateTime.now());
        if (gif != null) gifs.put(id, gif);
    }

    /** Bester Treffer: größte Wortüberdeckung, Geräte-Wörter des Suchbegriffs müssen vorkommen. */
    static JsonNode best(String term, JsonNode data) {
        if (data == null || !data.isArray()) return null;
        JsonNode best = null;
        double bestScore = MIN_SCORE - 1e-9;
        for (JsonNode item : data) {
            double s = score(term, item.path("name").asText(""));
            if (s > bestScore && !item.path("gifUrl").asText("").isBlank()) {
                best = item;
                bestScore = s;
            }
        }
        return best;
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
