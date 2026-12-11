package de.bebetter.nutrition.service;

import com.fasterxml.jackson.databind.JsonNode;
import de.bebetter.nutrition.domain.MealImage;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Beispielfoto zu einem Gericht von Pixabay (kostenlos, Key über PIXABAY_API_KEY).
 * Pixabay erlaubt kein dauerhaftes Direktverlinken: Das Bild wird einmal geladen, in der eigenen Datenbank
 * gespeichert und über GET /nutrition/images/{id} ausgeliefert. Ein Bild je Suchbegriff, also kostet ein
 * Gericht nur einmal eine Pixabay-Anfrage. Ohne Key oder bei Fehlern gibt es einfach kein Bild.
 * Angezeigt werden Fotograf und Pixabay als Quelle.
 */
@Component
public class MealImages {

    private static final Logger log = LoggerFactory.getLogger(MealImages.class);
    static final int MAX_BYTES = 1_500_000;
    /** Nach einem Treffer ohne Bild 24 h nicht erneut fragen (Pixabay bittet um Zwischenspeichern) */
    private static final Duration MISS_TTL = Duration.ofHours(24);

    private final RestClient client;
    private final String apiKey;
    private final boolean enabled;
    private final JdbcClient db;
    private final Clock clock;
    private final Map<String, Instant> misses = new ConcurrentHashMap<>();

    @Autowired
    public MealImages(RestClient.Builder builder, JdbcClient db, Clock clock,
                      @Value("${PIXABAY_API_KEY:}") String apiKey,
                      @Value("${PIXABAY_BASE_URL:https://pixabay.com}") String baseUrl) {
        this(builder.clone().requestFactory(timeouts()), db, clock, apiKey, baseUrl, true);
    }

    /** Ohne eigene Zeitgrenzen, für Tests mit einem vorbereiteten Builder (MockRestServiceServer) */
    public static MealImages forTest(RestClient.Builder builder, JdbcClient db, Clock clock, String apiKey, String baseUrl) {
        return new MealImages(builder, db, clock, apiKey, baseUrl, true);
    }

    private MealImages(RestClient.Builder builder, JdbcClient db, Clock clock, String apiKey, String baseUrl,
                       boolean prepared) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.enabled = !this.apiKey.isEmpty();
        this.client = builder.baseUrl(baseUrl).build();
        this.db = db;
        this.clock = clock;
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(6));
        return factory;
    }

    static String query(String dish) {
        if (dish == null) return "";
        String q = dish.toLowerCase().replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
        return q.length() > 100 ? q.substring(0, 100) : q;
    }

    public MealImage find(String dish) {
        String query = query(dish);
        if (query.isEmpty()) return null;
        Optional<MealImage> stored = stored(query);
        if (stored.isPresent() || !enabled) return stored.orElse(null);
        Instant miss = misses.get(query);
        if (miss != null && miss.plus(MISS_TTL).isAfter(clock.instant())) return null;
        Optional<MealImage> loaded = load(query);
        if (loaded.isEmpty()) misses.put(query, clock.instant());
        return loaded.orElse(null);
    }

    private Optional<MealImage> stored(String query) {
        return db.sql("SELECT id, fotograf, quelle FROM gericht_bild WHERE suchbegriff = ?").param(query)
                .query((rs, n) -> new MealImage("/nutrition/images/" + rs.getLong("id"), rs.getString("fotograf"),
                        rs.getString("quelle")))
                .optional();
    }

    private Optional<MealImage> load(String query) {
        try {
            JsonNode result = client.get()
                    .uri(u -> u.path("/api/").queryParam("key", apiKey).queryParam("q", query)
                            .queryParam("image_type", "photo").queryParam("category", "food")
                            .queryParam("safesearch", "true").queryParam("per_page", 3).build())
                    .retrieve().body(JsonNode.class);
            JsonNode hit = result == null ? null : result.path("hits").path(0);
            if (hit == null || hit.isMissingNode()) return Optional.empty();
            String imageUrl = hit.path("webformatURL").asText("");
            if (!allowedHost(imageUrl)) return Optional.empty();
            byte[] data = client.get().uri(URI.create(imageUrl)).retrieve().body(byte[].class);
            if (data == null || data.length == 0 || data.length > MAX_BYTES) return Optional.empty();
            String mime = PhotoCheck.mimeType(data, null);
            if (mime.equals("image/webp")) return Optional.empty();
            String user = hit.path("user").asText("Pixabay");
            String page = hit.path("pageURL").asText("https://pixabay.com");
            if (!page.startsWith("https://pixabay.com/")) page = "https://pixabay.com/";
            long id = db.sql("""
                    INSERT INTO gericht_bild (suchbegriff, daten, mime, fotograf, quelle, geladen_am)
                    VALUES (?, ?, ?, ?, ?, ?)
                    ON CONFLICT (suchbegriff) DO UPDATE SET suchbegriff = EXCLUDED.suchbegriff
                    RETURNING id
                    """).params(query, data, mime, user.length() > 120 ? user.substring(0, 120) : user, page,
                    OffsetDateTime.now(clock)).query(Long.class).single();
            return Optional.of(new MealImage("/nutrition/images/" + id, user, page));
        } catch (RestClientException | de.bebetter.nutrition.web.ApiException e) {
            log.warn("Pixabay image not loaded: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** Nur Bilder von Pixabays eigenen Servern laden */
    static boolean allowedHost(String url) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null
                    && (host.equals("pixabay.com") || host.endsWith(".pixabay.com"));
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
