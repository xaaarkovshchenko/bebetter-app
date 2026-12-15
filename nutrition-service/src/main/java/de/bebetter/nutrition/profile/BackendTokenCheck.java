package de.bebetter.nutrition.profile;

import de.bebetter.nutrition.config.NutritionProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Fragt beim Haupt-Backend (GET /auth/check), ob ein Token noch gilt: nicht abgemeldet, Konto nicht gelöscht,
 * Passwort seitdem nicht geändert. Die Signatur allein zeigt das nicht.
 * Gültige Antworten werden 60 Sekunden gemerkt (je Token-ID), damit nicht jede Anfrage das Backend fragt;
 * ein abgemeldetes Token gilt hier also höchstens noch 60 Sekunden. Ist das Backend nicht erreichbar,
 * wird abgelehnt (lieber kurz nicht nutzbar als ein abgemeldetes Token annehmen).
 */
@Component
public class BackendTokenCheck {

    private static final Logger log = LoggerFactory.getLogger(BackendTokenCheck.class);
    static final Duration CACHE = Duration.ofSeconds(60);
    private static final int MAX_CACHED = 10_000;

    private final RestClient client;
    private final Clock clock;
    private final Map<String, Instant> validUntil = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public BackendTokenCheck(RestClient.Builder builder, NutritionProperties props, Clock clock) {
        this(builder.baseUrl(props.backendUrl()).requestFactory(timeouts()).build(), clock);
    }

    /** Für Tests mit einem vorbereiteten RestClient. */
    public BackendTokenCheck(RestClient client, Clock clock) {
        this.client = client;
        this.clock = clock;
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return factory;
    }

    public boolean isActive(Jwt jwt) {
        Instant now = Instant.now(clock);
        String key = jwt.getId() != null ? jwt.getId() : jwt.getTokenValue();
        Instant until = validUntil.get(key);
        if (until != null && until.isAfter(now)) return true;
        try {
            client.get().uri("/auth/check")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt.getTokenValue())
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            validUntil.remove(key);
            return false;
        } catch (RestClientException e) {
            log.warn("Backend token check not reachable: {}", e.getClass().getSimpleName());
            return false;
        }
        if (validUntil.size() > MAX_CACHED) validUntil.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
        Instant expires = jwt.getExpiresAt();
        Instant cached = now.plus(CACHE);
        validUntil.put(key, expires != null && expires.isBefore(cached) ? expires : cached);
        return true;
    }
}
