package de.bebetter.nutrition.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import de.bebetter.nutrition.domain.MealImage;
import de.bebetter.nutrition.web.ApiException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

/**
 * Fotos zu Gerichten von Openverse (https://openverse.org, offene Suche für Creative-Commons-Bilder aus
 * Flickr, Wikimedia u. a.). Kein Key nötig; ohne Anmeldung gilt ein kleineres Anfrage-Limit.
 * <ul>
 *   <li>Vorschlag je Gericht ({@link #find}): nur wenn der Nutzer Meal ideas anfordert. Das Vorschaubild
 *       (Openverse-Thumbnail) wird einmal geladen, in gericht_bild gespeichert und über
 *       GET /nutrition/images/{id} ausgeliefert. Ein Gericht kostet also nur einmal eine Anfrage.</li>
 *   <li>Namensnennung: Fotograf, Link zur Quelle und Lizenz mit Link werden mitgespeichert und angezeigt.</li>
 *   <li>Meldet Openverse 429, wird 15 Minuten nicht mehr gefragt; die App läuft ohne Fotos weiter.</li>
 * </ul>
 * Abschalten mit MEAL_IMAGES_ENABLED=false (z. B. in Tests).
 */
@Component
public class MealImages {

    private static final Logger log = LoggerFactory.getLogger(MealImages.class);
    static final int MAX_BYTES = 1_500_000;
    private static final Duration MISS_TTL = Duration.ofHours(24);
    private static final Duration LIMIT_PAUSE = Duration.ofMinutes(15);
    private static final String HOST = "api.openverse.org";
    private static final Pattern ID = Pattern.compile("^[0-9a-fA-F-]{36}$");
    private static final String USER_AGENT = "BeBetter-Fitness-App/1.0 (nutrition meal ideas)";

    private final RestClient client;
    private final boolean enabled;
    private final JdbcClient db;
    private final Clock clock;
    private final Map<String, Instant> misses = new ConcurrentHashMap<>();
    private volatile Instant blockedUntil = Instant.MIN;

    @Autowired
    public MealImages(RestClient.Builder builder, JdbcClient db, Clock clock,
                      @Value("${MEAL_IMAGES_ENABLED:true}") boolean enabled,
                      @Value("${OPENVERSE_URL:https://api.openverse.org/v1}") String baseUrl) {
        this(builder.clone().requestFactory(timeouts()), db, clock, enabled, baseUrl, true);
    }

    /** Ohne eigene Zeitgrenzen, für Tests mit einem vorbereiteten Builder (MockRestServiceServer) */
    public static MealImages forTest(RestClient.Builder builder, JdbcClient db, Clock clock, boolean enabled,
                                     String baseUrl) {
        return new MealImages(builder, db, clock, enabled, baseUrl, true);
    }

    private MealImages(RestClient.Builder builder, JdbcClient db, Clock clock, boolean enabled, String baseUrl,
                       boolean prepared) {
        this.enabled = enabled;
        this.client = builder.baseUrl(baseUrl).defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT).build();
        this.db = db;
        this.clock = clock;
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(8));
        return factory;
    }

    static String query(String dish) {
        if (dish == null) return "";
        String q = dish.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
        return q.length() > 100 ? q.substring(0, 100) : q;
    }

    /** Vorschlag zu einem Gericht (oder null). Fehler bleiben still: dann eben ohne Foto. */
    public MealImage find(String dish) {
        String query = query(dish);
        if (query.isEmpty()) return null;
        Optional<MealImage> stored = stored(query);
        if (stored.isPresent() || !enabled) return stored.orElse(null);
        Instant miss = misses.get(query);
        if (miss != null && miss.plus(MISS_TTL).isAfter(clock.instant())) return null;
        if (limited()) return null;
        try {
            // Lange Gerichtnamen finden bei Openverse oft nichts: dann mit kürzeren Begriffen nachsuchen
            for (String term : fallbackTerms(query)) {
                if (limited()) return null;
                JsonNode first = api(u -> u.path("/images/").queryParam("q", term).queryParam("page_size", 5)
                        .queryParam("mature", "false")).path("results").path(0);
                Optional<MealImage> loaded = store(query, first);
                if (loaded.isPresent()) return loaded.get();
            }
            misses.put(query, clock.instant());
            return null;
        } catch (RestClientException | ApiException e) {
            log.warn("Openverse image not loaded: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    private static final java.util.Set<String> FILLERS = java.util.Set.of(
            "with", "and", "on", "of", "the", "a", "an", "in", "plus", "or", "to", "side");

    /** Höchstens drei Suchbegriffe: ganzer Name, ohne Füllwörter, die ersten zwei Hauptwörter */
    public static List<String> fallbackTerms(String query) {
        List<String> words = java.util.Arrays.stream(query.split(" "))
                .filter(w -> !w.isBlank() && !FILLERS.contains(w)).toList();
        java.util.LinkedHashSet<String> terms = new java.util.LinkedHashSet<>();
        terms.add(query);
        if (!words.isEmpty()) {
            terms.add(String.join(" ", words.subList(0, Math.min(3, words.size()))));
            terms.add(String.join(" ", words.subList(0, Math.min(2, words.size()))));
        }
        return terms.stream().limit(3).toList();
    }

    private JsonNode api(Consumer<UriBuilder> path) {
        try {
            JsonNode body = client.get().uri(u -> {
                path.accept(u);
                return u.build();
            }).retrieve().body(JsonNode.class);
            return body == null ? JsonNodeFactory.instance.objectNode() : body;
        } catch (HttpClientErrorException.TooManyRequests e) {
            Instant pause = clock.instant().plus(LIMIT_PAUSE);
            if (pause.isAfter(blockedUntil)) blockedUntil = pause;
            log.info("Openverse rate limit reached, pausing photo requests for 15 minutes.");
            throw e;
        }
    }

    private boolean limited() {
        return clock.instant().isBefore(blockedUntil);
    }

    private static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }

    private static String creator(JsonNode r) {
        String c = r.path("creator").asText("").trim();
        return cut(c.isEmpty() ? "Unknown" : c, 120);
    }

    /** Link zur Originalseite (nur https), sonst Openverse-Detailseite */
    private static String source(JsonNode r) {
        String page = r.path("foreign_landing_url").asText("");
        if (page.startsWith("https://") && page.length() <= 500) return page;
        String id = r.path("id").asText("");
        return ID.matcher(id).matches() ? "https://openverse.org/image/" + id : "https://openverse.org/";
    }

    /** z. B. "CC BY 2.0", "CC0 1.0", "Public Domain" */
    static String licenseLabel(JsonNode r) {
        String license = r.path("license").asText("").trim().toLowerCase(Locale.ROOT);
        String version = r.path("license_version").asText("").trim();
        if (license.isEmpty()) return null;
        String label = switch (license) {
            case "pdm" -> "Public Domain";
            case "cc0" -> "CC0" + (version.isEmpty() ? "" : " " + version);
            default -> "CC " + license.toUpperCase(Locale.ROOT) + (version.isEmpty() ? "" : " " + version);
        };
        return cut(label, 40);
    }

    private static String licenseUrl(JsonNode r) {
        String url = r.path("license_url").asText("");
        return url.startsWith("https://creativecommons.org/") && url.length() <= 300 ? url : null;
    }

    private Optional<MealImage> stored(String key) {
        return db.sql("SELECT id, fotograf, quelle, lizenz, lizenz_url FROM gericht_bild WHERE suchbegriff = ?")
                .param(key)
                .query((rs, n) -> new MealImage("/nutrition/images/" + rs.getLong("id"), rs.getString("fotograf"),
                        rs.getString("quelle"), rs.getString("lizenz"), rs.getString("lizenz_url")))
                .optional();
    }

    /** Lädt das Openverse-Vorschaubild eines Treffers (nur von api.openverse.org) und speichert es unter key */
    private Optional<MealImage> store(String key, JsonNode r) {
        if (r == null || r.isMissingNode()) return Optional.empty();
        String thumb = r.path("thumbnail").asText("");
        if (!allowedHost(thumb)) return Optional.empty();
        byte[] data = client.get().uri(URI.create(thumb)).retrieve().body(byte[].class);
        if (data == null || data.length == 0 || data.length > MAX_BYTES) return Optional.empty();
        String mime;
        try {
            mime = PhotoCheck.mimeType(data, null);
        } catch (ApiException e) {
            return Optional.empty();   // kein JPEG/PNG/WebP
        }
        String user = creator(r);
        String page = source(r);
        String license = licenseLabel(r);
        String licenseUrl = licenseUrl(r);
        long id = db.sql("""
                INSERT INTO gericht_bild (suchbegriff, daten, mime, fotograf, quelle, lizenz, lizenz_url, geladen_am)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (suchbegriff) DO UPDATE SET suchbegriff = EXCLUDED.suchbegriff
                RETURNING id
                """).params(key, data, mime, user, page, license, licenseUrl, OffsetDateTime.now(clock))
                .query(Long.class).single();
        return Optional.of(new MealImage("/nutrition/images/" + id, user, page, license, licenseUrl));
    }

    /** Nur Bilder von Openverse selbst laden (Thumbnail-Dienst) */
    static boolean allowedHost(String url) {
        try {
            URI uri = URI.create(url);
            return "https".equals(uri.getScheme()) && HOST.equals(uri.getHost());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public record Stored(byte[] data, String mime) {
    }

    public Optional<Stored> image(long id) {
        return db.sql("SELECT daten, mime FROM gericht_bild WHERE id = ?").param(id)
                .query((rs, n) -> new Stored(rs.getBytes("daten"), rs.getString("mime"))).optional();
    }
}
