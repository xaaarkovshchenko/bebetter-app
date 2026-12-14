package de.bebetter.nutrition.service;

import com.fasterxml.jackson.databind.JsonNode;
import de.bebetter.nutrition.domain.MealImage;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import de.bebetter.nutrition.web.ApiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Beispielfoto zu einem Gericht von Pixabay (kostenlos, Key über PIXABAY_API_KEY).
 * Pixabay erlaubt kein dauerhaftes Direktverlinken: Das Bild wird einmal geladen, in der eigenen Datenbank
 * gespeichert und über GET /nutrition/images/{id} ausgeliefert. Ein Bild je Suchbegriff, also kostet ein
 * Gericht nur einmal eine Pixabay-Anfrage. Ohne Key oder bei Fehlern gibt es einfach kein Bild.
 * Angezeigt werden Fotograf und Pixabay als Quelle.
 * <p>
 * Zusätzlich kann der Nutzer selbst suchen ({@link #search}) und ein Foto übernehmen ({@link #pick}). Die
 * Suchtreffer zeigt das Frontend nur vorübergehend direkt von Pixabay (erlaubt); ein übernommenes Foto wird
 * wie oben geladen und gespeichert. Suchen werden 24 h zwischengespeichert (Pixabay verlangt das), und wenn
 * Pixabay 429 oder X-RateLimit-Remaining 0 meldet, wird bis zum Reset nicht mehr gefragt.
 * Es reicht der normale kostenlose Key (Bildgröße 640 px), ohne Hi-Res-Freigabe.
 */
@Component
public class MealImages {

    private static final Logger log = LoggerFactory.getLogger(MealImages.class);
    static final int MAX_BYTES = 1_500_000;
    /** Nach einem Treffer ohne Bild 24 h nicht erneut fragen (Pixabay bittet um Zwischenspeichern) */
    private static final Duration MISS_TTL = Duration.ofHours(24);
    static final Duration SEARCH_TTL = Duration.ofHours(24);
    private static final int MAX_SEARCHES = 300;
    static final int MAX_QUERY = 80;
    private static final Duration LIMIT_PAUSE = Duration.ofMinutes(1);

    private final RestClient client;
    private final String apiKey;
    private final boolean enabled;
    private final JdbcClient db;
    private final Clock clock;
    private final Map<String, Instant> misses = new ConcurrentHashMap<>();
    private final Map<String, CachedSearch> searches = new ConcurrentHashMap<>();
    private volatile Instant blockedUntil = Instant.MIN;

    /** Ein Suchtreffer: preview/web nur zum vorübergehenden Anzeigen der Treffer */
    public record Hit(long id, String preview, String web, int width, int height, String photographer,
                      String pageUrl) {
    }

    private record CachedSearch(List<Hit> hits, Instant expires) {
    }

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
        if (limited()) return null;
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
            JsonNode hit = api(u -> u.queryParam("q", query).queryParam("image_type", "photo")
                    .queryParam("category", "food").queryParam("safesearch", "true").queryParam("per_page", 3))
                    .path("hits").path(0);
            return store(query, hit);
        } catch (RestClientException | ApiException e) {
            log.warn("Pixabay image not loaded: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /**
     * Eigene Suche des Nutzers (z. B. „Change photo“). Gleiche Suche 24 h aus dem Speicher.
     * Fehler: 400 ungültige Eingabe, 429 Limit, 503 kein Key oder Pixabay nicht erreichbar.
     */
    public List<Hit> search(String term) {
        String q = query(term);
        if (q.isEmpty() || q.length() > MAX_QUERY)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please enter a search term (1–" + MAX_QUERY + " characters).");
        requireKey();
        Instant now = clock.instant();
        CachedSearch cached = searches.get(q);
        if (cached != null && cached.expires().isAfter(now)) return cached.hits();
        if (limited()) throw tooMany();
        JsonNode result;
        try {
            result = api(u -> u.queryParam("q", q).queryParam("image_type", "photo")
                    .queryParam("safesearch", "true").queryParam("per_page", 12));
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw tooMany();
        } catch (RestClientException e) {
            throw unavailable(e);
        }
        List<Hit> hits = new ArrayList<>();
        for (JsonNode h : result.path("hits")) {
            String preview = h.path("previewURL").asText("");
            String web = h.path("webformatURL").asText("");
            if (!allowedHost(preview) || !allowedHost(web)) continue;
            hits.add(new Hit(h.path("id").asLong(), preview, web, h.path("webformatWidth").asInt(),
                    h.path("webformatHeight").asInt(), h.path("user").asText("Pixabay"), page(h)));
        }
        if (searches.size() >= MAX_SEARCHES) searches.entrySet().removeIf(e -> !e.getValue().expires().isAfter(now));
        if (searches.size() >= MAX_SEARCHES) searches.clear();
        searches.put(q, new CachedSearch(List.copyOf(hits), now.plus(SEARCH_TTL)));
        return List.copyOf(hits);
    }

    /** Übernimmt einen Suchtreffer: einmal laden, speichern, ab dann aus der eigenen Datenbank */
    public MealImage pick(long pixabayId) {
        if (pixabayId <= 0) throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid input.");
        String key = "pixabay:" + pixabayId;
        Optional<MealImage> stored = stored(key);
        if (stored.isPresent()) return stored.get();
        requireKey();
        if (limited()) throw tooMany();
        try {
            JsonNode hit = api(u -> u.queryParam("id", pixabayId)).path("hits").path(0);
            return store(key, hit).orElseThrow(() ->
                    new ApiException(HttpStatus.BAD_REQUEST, "This photo cannot be used. Please choose another one."));
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw tooMany();
        } catch (HttpClientErrorException.BadRequest e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This photo cannot be used. Please choose another one.");
        } catch (RestClientException e) {
            throw unavailable(e);
        }
    }

    /** Pixabay-API-Aufruf mit Key; liest die Rate-Limit-Header und sperrt bei 429 kurz */
    private JsonNode api(java.util.function.Consumer<org.springframework.web.util.UriBuilder> params) {
        try {
            ResponseEntity<JsonNode> response = client.get()
                    .uri(u -> {
                        u.path("/api/").queryParam("key", apiKey);
                        params.accept(u);
                        return u.build();
                    })
                    .retrieve().toEntity(JsonNode.class);
            readLimit(response.getHeaders());
            return response.getBody() == null ? JsonNodeFactory.instance.objectNode() : response.getBody();
        } catch (HttpClientErrorException.TooManyRequests e) {
            readLimit(e.getResponseHeaders());
            Instant pause = clock.instant().plus(LIMIT_PAUSE);
            if (pause.isAfter(blockedUntil)) blockedUntil = pause;
            log.info("Pixabay rate limit reached.");
            throw e;
        }
    }

    /** X-RateLimit-Remaining 0 → für X-RateLimit-Reset Sekunden keine neuen Anfragen */
    private void readLimit(HttpHeaders headers) {
        if (headers == null) return;
        try {
            String remaining = headers.getFirst("X-RateLimit-Remaining");
            String reset = headers.getFirst("X-RateLimit-Reset");
            if (remaining != null && reset != null && Long.parseLong(remaining.trim()) <= 0) {
                Instant until = clock.instant().plusSeconds(Math.max(1, Long.parseLong(reset.trim())));
                if (until.isAfter(blockedUntil)) blockedUntil = until;
            }
        } catch (NumberFormatException ignored) {
            // Unbekanntes Format: dann ohne Sperre
        }
    }

    private boolean limited() {
        return clock.instant().isBefore(blockedUntil);
    }

    private void requireKey() {
        if (!enabled) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "Photo search is not set up. Add PIXABAY_API_KEY to the nutrition service environment.");
    }

    private static ApiException tooMany() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many photo searches right now. Please try again in a minute.");
    }

    private static ApiException unavailable(RestClientException e) {
        log.info("Pixabay not reachable: {}", e.getClass().getSimpleName());
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Photo search is temporarily unavailable. Please try again later.");
    }

    private static String page(JsonNode hit) {
        String page = hit.path("pageURL").asText("https://pixabay.com");
        return page.startsWith("https://pixabay.com/") ? page : "https://pixabay.com/";
    }

    /** Lädt das 640-px-Bild eines Treffers (nur von pixabay.com) und speichert es unter key */
    private Optional<MealImage> store(String key, JsonNode hit) {
        if (hit == null || hit.isMissingNode()) return Optional.empty();
        String imageUrl = hit.path("webformatURL").asText("");
        if (!allowedHost(imageUrl)) return Optional.empty();
        byte[] data = client.get().uri(URI.create(imageUrl)).retrieve().body(byte[].class);
        if (data == null || data.length == 0 || data.length > MAX_BYTES) return Optional.empty();
        String mime = PhotoCheck.mimeType(data, null);
        if (mime.equals("image/webp")) return Optional.empty();
        String user = hit.path("user").asText("Pixabay");
        String page = page(hit);
        long id = db.sql("""
                INSERT INTO gericht_bild (suchbegriff, daten, mime, fotograf, quelle, geladen_am)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (suchbegriff) DO UPDATE SET suchbegriff = EXCLUDED.suchbegriff
                RETURNING id
                """).params(key, data, mime, user.length() > 120 ? user.substring(0, 120) : user, page,
                OffsetDateTime.now(clock)).query(Long.class).single();
        return Optional.of(new MealImage("/nutrition/images/" + id, user, page));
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
