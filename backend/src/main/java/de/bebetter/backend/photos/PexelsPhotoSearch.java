package de.bebetter.backend.photos;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Bildersuche über die kostenlose Pexels API (https://www.pexels.com/api/).
 * <ul>
 *   <li>Key nur aus der Umgebungsvariable PEXELS_API_KEY (nie im Code/Repo); fehlt er, antwortet
 *       die Suche mit 503 und einer klaren Meldung, der Rest der App läuft normal.</li>
 *   <li>Gleiche Suche wird 24 Stunden aus dem Speicher beantwortet (Pexels erlaubt Caching).</li>
 *   <li>Rate-Limit: Pexels erlaubt 200 Anfragen pro Stunde. Wir bleiben mit einem eigenen
 *       Stundenfenster darunter und halten uns zusätzlich an X-Ratelimit-Remaining/-Reset
 *       sowie an HTTP 429.</li>
 *   <li>Kein Hintergrundjob: gesucht wird nur, wenn ein Nutzer im Frontend etwas anstößt.</li>
 * </ul>
 */
@Component
public class PexelsPhotoSearch {

    private static final Logger log = LoggerFactory.getLogger(PexelsPhotoSearch.class);
    static final Duration CACHE_TTL = Duration.ofHours(24);
    static final int MAX_CACHE_ENTRIES = 500;
    static final int MAX_QUERY_LENGTH = 80;
    static final int MAX_PER_PAGE = 30;
    private static final Duration WINDOW = Duration.ofHours(1);
    private static final Set<String> ORIENTATIONS = Set.of("landscape", "portrait", "square");

    private final RestClient client;
    private final String apiKey;
    private final int hourlyLimit;
    private final Clock clock;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final Deque<Instant> recentCalls = new ArrayDeque<>();
    private Instant blockedUntil = Instant.MIN;

    public PexelsPhotoSearch(RestClient.Builder builder, Clock clock,
                             @Value("${PEXELS_API_KEY:}") String apiKey,
                             @Value("${PEXELS_API_URL:https://api.pexels.com/v1}") String baseUrl,
                             @Value("${PEXELS_HOURLY_LIMIT:150}") int hourlyLimit) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = builder.clone().baseUrl(baseUrl).requestFactory(factory).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.hourlyLimit = Math.max(1, hourlyLimit);
        this.clock = clock;
        if (this.apiKey.isEmpty())
            log.info("PEXELS_API_KEY is not set: photo search is disabled.");
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    /**
     * Sucht Fotos. query ist Pflicht (1–80 Zeichen), perPage 1–30, orientation optional
     * (landscape, portrait, square).
     */
    public PhotoResponse search(String query, int perPage, String orientation) {
        String q = normalize(query);
        if (q.isEmpty() || q.length() > MAX_QUERY_LENGTH)
            throw new PhotoSearchException(HttpStatus.BAD_REQUEST,
                    "Please enter a search term (1–" + MAX_QUERY_LENGTH + " characters).");
        int size = Math.min(Math.max(perPage, 1), MAX_PER_PAGE);
        String orient = orientation == null ? "" : orientation.trim().toLowerCase(Locale.ROOT);
        if (!orient.isEmpty() && !ORIENTATIONS.contains(orient))
            throw new PhotoSearchException(HttpStatus.BAD_REQUEST,
                    "Orientation must be landscape, portrait or square.");
        if (!isConfigured())
            throw new PhotoSearchException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Photo search is not set up. Add PEXELS_API_KEY to the backend environment.");

        String key = q + "|" + size + "|" + orient;
        Instant now = clock.instant();
        Cached hit = cache.get(key);
        if (hit != null && hit.expires().isAfter(now)) return hit.response();

        reserveCall(now);
        JsonNode body = fetch(q, size, orient);
        PhotoResponse response = map(q, body);
        if (cache.size() >= MAX_CACHE_ENTRIES) evict(now);
        cache.put(key, new Cached(response, now.plus(CACHE_TTL)));
        return response;
    }

    /** Eigenes Stundenfenster plus Sperre aus Pexels-Antworten. */
    private synchronized void reserveCall(Instant now) {
        if (now.isBefore(blockedUntil)) throw limitReached();
        while (!recentCalls.isEmpty() && !recentCalls.peekFirst().isAfter(now.minus(WINDOW)))
            recentCalls.pollFirst();
        if (recentCalls.size() >= hourlyLimit) throw limitReached();
        recentCalls.addLast(now);
    }

    private synchronized void blockUntil(Instant until) {
        if (until.isAfter(blockedUntil)) blockedUntil = until;
    }

    private PhotoSearchException limitReached() {
        return new PhotoSearchException(HttpStatus.TOO_MANY_REQUESTS,
                "Too many photo searches right now. Please try again later.");
    }

    private JsonNode fetch(String q, int size, String orient) {
        try {
            ResponseEntity<JsonNode> entity = client.get()
                    .uri(u -> {
                        u.path("/search").queryParam("query", q).queryParam("per_page", size);
                        if (!orient.isEmpty()) u.queryParam("orientation", orient);
                        return u.build();
                    })
                    .header(HttpHeaders.AUTHORIZATION, apiKey)
                    .retrieve()
                    .toEntity(JsonNode.class);
            readLimitHeaders(entity.getHeaders());
            return entity.getBody();
        } catch (HttpClientErrorException.TooManyRequests ex) {
            readLimitHeaders(ex.getResponseHeaders());
            blockUntil(clock.instant().plus(Duration.ofMinutes(15)));
            throw limitReached();
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden ex) {
            log.warn("Pexels rejected the API key (HTTP {}).", ex.getStatusCode().value());
            throw new PhotoSearchException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Photo search is not available: the Pexels API key was rejected.");
        } catch (RestClientException ex) {
            log.info("Pexels not reachable: {}", ex.getMessage());
            throw new PhotoSearchException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Photo search is temporarily unavailable. Please try again later.");
        }
    }

    /** X-Ratelimit-Remaining = 0 → bis X-Ratelimit-Reset (Unix-Sekunden) nicht mehr anfragen. */
    private void readLimitHeaders(HttpHeaders headers) {
        if (headers == null) return;
        String remaining = headers.getFirst("X-Ratelimit-Remaining");
        String reset = headers.getFirst("X-Ratelimit-Reset");
        try {
            if (remaining != null && Long.parseLong(remaining.trim()) <= 0 && reset != null)
                blockUntil(Instant.ofEpochSecond(Long.parseLong(reset.trim())));
        } catch (NumberFormatException ignored) {
            // Unbekanntes Format: eigenes Stundenfenster reicht.
        }
    }

    private void evict(Instant now) {
        cache.entrySet().removeIf(e -> !e.getValue().expires().isAfter(now));
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.entrySet().stream()
                    .min(Map.Entry.comparingByValue(java.util.Comparator.comparing(Cached::expires)))
                    .ifPresent(e -> cache.remove(e.getKey()));
        }
    }

    static String normalize(String query) {
        return query == null ? "" : query.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    static PhotoResponse map(String query, JsonNode body) {
        List<PhotoResponse.Photo> photos = new ArrayList<>();
        if (body != null) {
            for (JsonNode p : body.path("photos")) {
                JsonNode src = p.path("src");
                String medium = src.path("medium").asText(null);
                if (medium == null) continue;
                photos.add(new PhotoResponse.Photo(
                        p.path("id").asLong(),
                        p.path("alt").asText(""),
                        p.path("width").asInt(),
                        p.path("height").asInt(),
                        p.path("avg_color").asText(null),
                        src.path("small").asText(medium),
                        medium,
                        src.path("large").asText(medium),
                        p.path("photographer").asText(""),
                        p.path("photographer_url").asText(null),
                        p.path("url").asText(null)));
            }
        }
        return new PhotoResponse(query, photos, "Pexels", "https://www.pexels.com");
    }

    private record Cached(PhotoResponse response, Instant expires) {
    }
}
