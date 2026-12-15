package de.bebetter.nutrition.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.PhotoEstimate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Groq (OpenAI-kompatible Chat-Schnittstelle) als Ausweich-KI, wenn Gemini nicht antwortet.
 * Braucht ein Modell, das Bilder versteht (GROQ_MODEL, mehrere durch Komma). JSON-Modus statt festem Schema:
 * Das Format steht im Auftrag, die Antwort wird genauso geprüft wie bei Gemini (AiAnswers).
 */
public class GroqNutritionAi implements NutritionAi {

    private static final Logger log = LoggerFactory.getLogger(GroqNutritionAi.class);

    private final RestClient client;
    private final List<String> models;
    private final ObjectMapper json;
    private final Set<String> missing = ConcurrentHashMap.newKeySet();
    private volatile String lastUsed;

    public GroqNutritionAi(RestClient.Builder builder, String baseUrl, String apiKey, String models,
                           ObjectMapper json) {
        this.client = builder.baseUrl(baseUrl).defaultHeader("Authorization", "Bearer " + apiKey).build();
        this.models = java.util.Arrays.stream(models.split(",")).map(String::trim).filter(m -> !m.isEmpty())
                .distinct().toList();
        this.json = json;
        this.lastUsed = this.models.isEmpty() ? "groq" : "groq/" + this.models.get(0);
    }

    @Override
    public String modelName() {
        return lastUsed;
    }

    @Override
    public PhotoEstimate estimatePhoto(byte[] image, String mimeType, Integer grams) {
        String dataUrl = "data:" + mimeType + ";base64," + Base64.getEncoder().encodeToString(image);
        List<Map<String, Object>> content = List.of(
                Map.of("type", "text", "text", AiAnswers.photoTask(grams) + "\n" + AiAnswers.PHOTO_FORMAT),
                Map.of("type", "image_url", "image_url", Map.of("url", dataUrl)));
        return AiAnswers.photo(call(content));
    }

    @Override
    public List<Meal> planMeals(MealPlanRequest r) {
        return AiAnswers.plan(call(AiAnswers.planTask(r) + "\n" + AiAnswers.PLAN_FORMAT), r);
    }

    private JsonNode call(Object userContent) {
        AiUnavailableException.Reason last = AiUnavailableException.Reason.OTHER;
        for (String model : models) {
            if (missing.contains(model)) continue;
            Map<String, Object> body = Map.of(
                    "model", model,
                    "messages", List.of(
                            Map.of("role", "system", "content", AiRules.systemInstruction()),
                            Map.of("role", "user", "content", userContent)),
                    "response_format", Map.of("type", "json_object"),
                    "temperature", 0.3,
                    "max_completion_tokens", 2048);
            try {
                JsonNode response = client.post().uri("/openai/v1/chat/completions")
                        .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
                lastUsed = "groq/" + model;
                String text = response == null ? "" : response.path("choices").path(0).path("message")
                        .path("content").asText("");
                JsonNode answer = json.readTree(text);
                if (answer == null || !answer.isObject()) throw new AiUnavailableException("No JSON object", false);
                return answer;
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                log.warn("Groq {} answered HTTP {}", model, status);
                if (status == 404 || status == 400) {
                    // Modell gibt es nicht (mehr) oder es versteht keine Bilder: nächstes Modell
                    missing.add(model);
                    continue;
                }
                last = status == 429 ? AiUnavailableException.Reason.RATE_LIMITED
                        : status >= 500 ? AiUnavailableException.Reason.OVERLOADED : AiUnavailableException.Reason.OTHER;
            } catch (RestClientException e) {
                log.warn("Groq {} not reachable: {}", model, e.getClass().getSimpleName());
                last = AiUnavailableException.Reason.OVERLOADED;
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new AiUnavailableException("Invalid JSON from Groq", false);
            }
        }
        throw new AiUnavailableException("All Groq models failed", last);
    }
}
