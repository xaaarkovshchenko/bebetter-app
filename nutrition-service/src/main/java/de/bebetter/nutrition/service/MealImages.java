package de.bebetter.nutrition.service;

import com.fasterxml.jackson.databind.JsonNode;
import de.bebetter.nutrition.domain.MealImage;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Sucht ein passendes Foto zu einem Gericht bei Pexels (kostenlos, Key über PEXELS_API_KEY).
 * Ohne Key oder bei Fehlern gibt es einfach kein Bild. Ergebnisse werden im Speicher gemerkt,
 * damit gleiche Gerichte das Pexels-Limit nicht belasten. Pexels verlangt die Nennung von Fotograf und Quelle.
 */
@Component
public class MealImages {

    private static final Logger log = LoggerFactory.getLogger(MealImages.class);
    private static final int MAX_CACHE = 500;

    private final RestClient client;
    private final boolean enabled;
    private final Map<String, Optional<MealImage>> cache = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public MealImages(RestClient.Builder builder, @Value("${PEXELS_API_KEY:}") String apiKey,
                      @Value("${PEXELS_BASE_URL:https://api.pexels.com}") String baseUrl) {
        this(builder.clone().requestFactory(timeouts()), apiKey, baseUrl, true);
    }

    /** Ohne eigene Zeitgrenzen, für Tests mit einem vorbereiteten Builder */
    public MealImages(RestClient.Builder builder, String apiKey, String baseUrl, boolean ignored) {
        this.enabled = apiKey != null && !apiKey.isBlank();
        this.client = builder.baseUrl(baseUrl)
                .defaultHeader("Authorization", enabled ? apiKey.trim() : "").build();
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return factory;
    }

    public MealImage find(String dish) {
        if (!enabled || dish == null || dish.isBlank()) return null;
        String query = dish.toLowerCase().replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
        if (query.isEmpty()) return null;
        Optional<MealImage> cached = cache.get(query);
        if (cached != null) return cached.orElse(null);
        Optional<MealImage> found = search(query);
        if (cache.size() >= MAX_CACHE) cache.clear();
        cache.put(query, found);
        return found.orElse(null);
    }

    private Optional<MealImage> search(String query) {
        try {
            JsonNode result = client.get()
                    .uri(u -> u.path("/v1/search").queryParam("query", query + " food")
                            .queryParam("per_page", 1).queryParam("orientation", "landscape").build())
                    .retrieve().body(JsonNode.class);
            JsonNode photo = result == null ? null : result.path("photos").path(0);
            if (photo == null || photo.isMissingNode()) return Optional.empty();
            String url = photo.path("src").path("medium").asText("");
            if (!url.startsWith("https://")) return Optional.empty();
            return Optional.of(new MealImage(url, photo.path("photographer").asText("Pexels"),
                    photo.path("url").asText("https://www.pexels.com")));
        } catch (RestClientException e) {
            log.warn("Pexels search failed: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
