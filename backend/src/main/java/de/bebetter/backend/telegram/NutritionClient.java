package de.bebetter.backend.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Ruft den Ernährungsdienst im Namen eines Nutzers auf (Foto schätzen, Eintrag speichern).
 * Das Token erzeugt der Bot für genau diesen Nutzer; der Dienst prüft Einwilligung und Tageslimits selbst.
 */
@Component
public class NutritionClient {

    /** Ein Ergebnis der Foto-Schätzung (Felder wie PhotoEstimate im Ernährungsdienst). */
    public record Estimate(String dish, int kcal, int protein, int carbs, int fat, String confidence) {}

    /** Fehlermeldung des Ernährungsdienstes für den Nutzer (z. B. fehlende KI-Einwilligung, Tageslimit). */
    public static class NutritionException extends RuntimeException {
        public NutritionException(String message) {
            super(message);
        }
    }

    private final RestClient client;

    public NutritionClient(RestClient.Builder builder, TelegramProperties props) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(60_000);   // KI-Schätzung kann einige Sekunden dauern
        String base = props.nutritionUrl() == null ? "http://localhost:8081" : props.nutritionUrl().replaceAll("/+$", "");
        this.client = builder.clone().requestFactory(factory).baseUrl(base).build();
    }

    public Estimate estimate(String token, byte[] photo, String language) {
        return estimate(token, photo, language, null);
    }

    /** grams: Menge der Mahlzeit, wenn der Nutzer sie angegeben hat (sonst null). */
    public Estimate estimate(String token, byte[] photo, String language, Integer grams) {
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("image", new ByteArrayResource(photo) {
            @Override
            public String getFilename() {
                return "telegram.jpg";
            }
        });
        JsonNode body = call(() -> client.post().uri(grams == null ? "/nutrition/photo" : "/nutrition/photo?grams=" + grams)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaders.ACCEPT_LANGUAGE, language)
                .contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                .retrieve().body(JsonNode.class));
        JsonNode total = body.path("total");
        return new Estimate(body.path("dish").asText("?"), total.path("kcal").asInt(), total.path("proteinG").asInt(),
                total.path("carbsG").asInt(), total.path("fatG").asInt(), body.path("confidence").asText("-"));
    }

    public void save(String token, Estimate e, String language) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("description", e.dish());
        entry.put("kcal", e.kcal());
        entry.put("protein", e.protein());
        entry.put("carbs", e.carbs());
        entry.put("fat", e.fat());
        entry.put("source", "photo");
        entry.put("confidence", e.confidence());
        call(() -> client.post().uri("/nutrition/log")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(HttpHeaders.ACCEPT_LANGUAGE, language)
                .contentType(MediaType.APPLICATION_JSON).body(entry)
                .retrieve().body(JsonNode.class));
    }

    /** Gläser Wasser heute. */
    public int water(String token) {
        JsonNode body = call(() -> client.get().uri("/nutrition/today")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).retrieve().body(JsonNode.class));
        return body.path("water").asInt(0);
    }

    public int setWater(String token, int glasses) {
        JsonNode body = call(() -> client.put().uri("/nutrition/water")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("glasses", glasses))
                .retrieve().body(JsonNode.class));
        return body.path("glasses").asInt(glasses);
    }

    private static JsonNode call(java.util.function.Supplier<JsonNode> request) {
        try {
            return request.get();
        } catch (RestClientResponseException e) {
            JsonNode error = e.getResponseBodyAs(JsonNode.class);
            String message = error == null ? null : error.path("message").asText(null);
            throw new NutritionException(message != null ? message : "The nutrition service is not available.");
        }
    }
}
