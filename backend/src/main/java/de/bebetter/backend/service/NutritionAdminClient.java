package de.bebetter.backend.service;

import de.bebetter.backend.telegram.TelegramProperties;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Holt die Kennzahlen des Ernährungsdienstes für das Admin-Dashboard (Mahlzeiten, KI-Nutzung).
 * Der Dienst erkennt das Backend am Header X-Admin-Key (HMAC von "admin-stats" mit dem gemeinsamen JWT_SECRET).
 * Ist der Dienst nicht erreichbar, bleibt das Ergebnis leer und das Dashboard zeigt einen Hinweis.
 */
@Component
public class NutritionAdminClient {

    public record DayCount(LocalDate date, int count) {}

    public record Stats(LocalDate day, String model, int aiLimit, int aiUsed, int plansToday, int photosToday,
                        long meals, long mealsToday, long usersWithMeals, List<DayCount> aiPerDay) {}

    private static final Logger log = LoggerFactory.getLogger(NutritionAdminClient.class);

    private final RestClient client;
    private final String key;

    public NutritionAdminClient(RestClient.Builder builder, TelegramProperties props,
                                @Value("${JWT_SECRET}") String secret) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2_000);
        factory.setReadTimeout(4_000);
        String base = props.nutritionUrl() == null ? "http://localhost:8081" : props.nutritionUrl().replaceAll("/+$", "");
        this.client = builder.clone().requestFactory(factory).baseUrl(base).build();
        this.key = key(secret);
    }

    /** Gleiche Formel wie AdminKeyFilter im Ernährungsdienst. */
    static String key(String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal("admin-stats".getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Antwortzeit des Gesundheitsaufrufs in Millisekunden; leer, wenn der Dienst nicht antwortet. */
    public Optional<Long> health() {
        long start = System.nanoTime();
        try {
            client.get().uri("/nutrition/health").retrieve().toBodilessEntity();
            return Optional.of((System.nanoTime() - start) / 1_000_000);
        } catch (RuntimeException e) {
            log.warn("Nutrition health check failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public Optional<Stats> stats() {
        try {
            return Optional.ofNullable(client.get().uri("/nutrition/internal/admin-stats")
                    .header("X-Admin-Key", key).retrieve().body(Stats.class));
        } catch (RuntimeException e) {
            log.warn("Nutrition stats not available: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
