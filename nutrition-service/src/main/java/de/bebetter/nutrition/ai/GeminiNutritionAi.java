package de.bebetter.nutrition.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.bebetter.nutrition.domain.Ingredient;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.PhotoEstimate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Google Gemini über die REST-Schnittstelle generateContent (ohne SDK).
 * Robustheit im Free Tier: Bei 429/500/503 wird mit kurzer Wartezeit erneut versucht, danach das nächste Modell.
 * Die Modellkette besteht aus GEMINI_MODEL (auch mehrere, durch Komma getrennt) und den Flash-Modellen,
 * die die Modellliste von Google für diesen Key anbietet. Ein Modell mit 404 wird übersprungen.
 * Die Antwort ist an ein festes JSON-Schema gebunden; was nicht passt, wird verworfen.
 * Gesendet werden nur Ziele, Vorlieben bzw. das Foto, nie Name, E-Mail oder IDs.
 */
public class GeminiNutritionAi implements NutritionAi {

    private static final Logger log = LoggerFactory.getLogger(GeminiNutritionAi.class);

    /** Wartezeiten zwischen den Versuchen pro Modell (ms) */
    static final long[] BACKOFF_MS = {1000, 3000};
    static final int MAX_MODELS = 4;
    /** Gesamtzeit für Gemini über alle Modelle; danach bleibt Zeit für Groq (Frontend wartet 90 s) */
    static final long BUDGET_MS = 30_000;
    private static final List<String> SKIP = List.of("image", "tts", "audio", "live", "embed", "native");

    /** Wartefunktion, im Test ersetzbar */
    public interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private final RestClient client;
    private final List<String> configured;
    private final ObjectMapper json;
    private final Sleeper sleeper;
    private volatile List<String> chain;
    private final java.util.Set<String> missing = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile String lastUsed;

    public GeminiNutritionAi(RestClient.Builder builder, String baseUrl, String apiKey, String models,
                             ObjectMapper json) {
        this(builder, baseUrl, apiKey, models, json, Thread::sleep);
    }

    public GeminiNutritionAi(RestClient.Builder builder, String baseUrl, String apiKey, String models,
                             ObjectMapper json, Sleeper sleeper) {
        this.client = builder.baseUrl(baseUrl).defaultHeader("x-goog-api-key", apiKey).build();
        this.configured = java.util.Arrays.stream(models.split(",")).map(String::trim)
                .map(m -> m.startsWith("models/") ? m.substring(7) : m).filter(m -> !m.isEmpty()).distinct().toList();
        this.json = json;
        this.sleeper = sleeper;
        this.lastUsed = configured.isEmpty() ? "gemini" : configured.get(0);
    }

    @Override
    public String modelName() {
        return lastUsed;
    }

    /** Modellkette: konfigurierte Modelle zuerst, dann passende Flash-Modelle aus der Modellliste (einmal geladen). */
    List<String> chain() {
        List<String> c = chain;
        if (c != null) return c;
        List<String> available = listModels();
        List<String> result = new ArrayList<>();
        for (String m : configured)
            if (available.isEmpty() || available.contains(m) || m.endsWith("-latest")) result.add(m);
        available.stream()
                .filter(m -> m.contains("flash") && SKIP.stream().noneMatch(m::contains))
                .sorted(java.util.Comparator.comparing((String m) -> !m.endsWith("-latest"))
                        .thenComparing(java.util.Comparator.reverseOrder()))
                .forEach(m -> { if (!result.contains(m)) result.add(m); });
        if (result.isEmpty()) result.addAll(configured);
        c = List.copyOf(result.subList(0, Math.min(MAX_MODELS, result.size())));
        log.info("Gemini model chain: {}", c);
        chain = c;
        return c;
    }

    private List<String> listModels() {
        try {
            JsonNode list = client.get().uri("/v1beta/models?pageSize=1000").retrieve().body(JsonNode.class);
            List<String> names = new ArrayList<>();
            if (list != null) for (JsonNode m : list.path("models")) {
                boolean generates = false;
                for (JsonNode method : m.path("supportedGenerationMethods"))
                    if ("generateContent".equals(method.asText())) generates = true;
                String name = m.path("name").asText("");
                if (generates && name.startsWith("models/")) names.add(name.substring(7));
            }
            return names;
        } catch (RestClientException e) {
            log.warn("Gemini model list not available: {}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    // ---------- Foto ----------

    private static final Map<String, Object> MACRO_PROPS = Map.of(
            "kcal", Map.of("type", "INTEGER"), "protein", Map.of("type", "INTEGER"),
            "carbs", Map.of("type", "INTEGER"), "fat", Map.of("type", "INTEGER"));

    static final Map<String, Object> PHOTO_SCHEMA = Map.of(
            "type", "OBJECT",
            "properties", Map.of(
                    "isFood", Map.of("type", "BOOLEAN"),
                    "dish", Map.of("type", "STRING"),
                    "confidence", Map.of("type", "STRING", "enum", List.of("low", "medium", "high")),
                    "note", Map.of("type", "STRING"),
                    "items", Map.of("type", "ARRAY", "items", Map.of(
                            "type", "OBJECT",
                            "properties", merge(Map.of("name", Map.of("type", "STRING"),
                                    "grams", Map.of("type", "INTEGER")), MACRO_PROPS),
                            "required", List.of("name", "grams", "kcal", "protein", "carbs", "fat")))),
            "required", List.of("isFood"));

    @Override
    public PhotoEstimate estimatePhoto(byte[] image, String mimeType, Integer grams) {
        return AiAnswers.photo(call(request(List.of(
                Map.of("inline_data", Map.of("mime_type", mimeType, "data", Base64.getEncoder().encodeToString(image))),
                Map.of("text", AiAnswers.photoTask(grams))), PHOTO_SCHEMA)));
    }

    // ---------- Plan ----------

    static final Map<String, Object> PLAN_SCHEMA = Map.of(
            "type", "OBJECT",
            "properties", Map.of(
                    "refused", Map.of("type", "BOOLEAN"),
                    "meals", Map.of("type", "ARRAY", "items", Map.of(
                            "type", "OBJECT",
                            "properties", merge(Map.of(
                                    "name", Map.of("type", "STRING"),
                                    "englishName", Map.of("type", "STRING"),
                                    "preparation", Map.of("type", "STRING"),
                                    "ingredients", Map.of("type", "ARRAY", "items", Map.of(
                                            "type", "OBJECT",
                                            "properties", Map.of("name", Map.of("type", "STRING"),
                                                    "grams", Map.of("type", "INTEGER")),
                                            "required", List.of("name", "grams")))), MACRO_PROPS),
                            "required", List.of("name", "preparation", "ingredients", "kcal", "protein", "carbs",
                                    "fat")))),
            "required", List.of("refused"));

    @Override
    public List<Meal> planMeals(MealPlanRequest r) {
        return AiAnswers.plan(call(request(List.of(Map.of("text", AiAnswers.planTask(r))), PLAN_SCHEMA)), r);
    }

    // ---------- Gemeinsam ----------

    private static Map<String, Object> request(List<Map<String, Object>> parts, Map<String, Object> schema) {
        return Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", AiRules.systemInstruction()))),
                "contents", List.of(Map.of("role", "user", "parts", parts)),
                "generationConfig", Map.of("responseMimeType", "application/json", "responseSchema", schema,
                        "temperature", 0.3));
    }

    private JsonNode call(Map<String, Object> body) {
        long deadline = System.currentTimeMillis() + BUDGET_MS;
        AiUnavailableException.Reason last = AiUnavailableException.Reason.OTHER;
        for (String model : chain()) {
            if (missing.contains(model)) continue;
            for (int attempt = 0; attempt <= BACKOFF_MS.length; attempt++) {
                if (System.currentTimeMillis() > deadline) break;
                try {
                    JsonNode response = client.post().uri("/v1beta/models/{model}:generateContent", model)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(body)
                            .retrieve()
                            .body(JsonNode.class);
                    lastUsed = model;
                    return answer(response);
                } catch (RestClientResponseException e) {
                    int status = e.getStatusCode().value();
                    // Inhalt der Fehlermeldung nicht loggen (kann Teile der Anfrage enthalten)
                    log.warn("Gemini {} answered HTTP {} (attempt {})", model, status, attempt + 1);
                    if (status == 404) {
                        missing.add(model);
                        break;
                    }
                    if (status == 429) last = AiUnavailableException.Reason.RATE_LIMITED;
                    else if (status == 500 || status == 503 || status == 504) last = AiUnavailableException.Reason.OVERLOADED;
                    else throw new AiUnavailableException("Gemini HTTP " + status, AiUnavailableException.Reason.OTHER);
                    if (attempt < BACKOFF_MS.length) pause(BACKOFF_MS[attempt]);
                } catch (RestClientException e) {
                    log.warn("Gemini {} not reachable: {}", model, e.getClass().getSimpleName());
                    last = AiUnavailableException.Reason.OVERLOADED;
                    break;
                }
            }
        }
        throw new AiUnavailableException("All Gemini models failed", last);
    }

    private void pause(long millis) {
        try {
            sleeper.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailableException("Interrupted", AiUnavailableException.Reason.OTHER);
        }
    }

    private JsonNode answer(JsonNode response) {
        String text = response == null ? "" : response.path("candidates").path(0).path("content").path("parts")
                .path(0).path("text").asText("");
        try {
            JsonNode answer = json.readTree(text);
            if (answer == null || !answer.isObject()) throw new AiUnavailableException("No JSON object", false);
            return answer;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new AiUnavailableException("Invalid JSON from Gemini", false);
        }
    }

    private static Map<String, Object> merge(Map<String, Object> a, Map<String, Object> b) {
        Map<String, Object> m = new java.util.LinkedHashMap<>(a);
        m.putAll(b);
        return m;
    }
}
