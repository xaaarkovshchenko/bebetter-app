package de.bebetter.nutrition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.bebetter.nutrition.ai.AiUnavailableException;
import de.bebetter.nutrition.ai.FallbackNutritionAi;
import de.bebetter.nutrition.ai.GroqNutritionAi;
import de.bebetter.nutrition.ai.MealPlanRequest;
import de.bebetter.nutrition.ai.NotFoodException;
import de.bebetter.nutrition.ai.NutritionAi;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.MealImage;
import de.bebetter.nutrition.domain.PhotoEstimate;
import de.bebetter.nutrition.service.MealImages;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GroqAndFallbackTest {

    private final ObjectMapper json = new ObjectMapper();
    private static final String CHAT = "https://groq.test/openai/v1/chat/completions";

    private String chatAnswer(String content) throws Exception {
        return json.writeValueAsString(Map.of("choices", List.of(Map.of("message", Map.of("content", content)))));
    }

    @Test
    void groqSendsImageAsDataUrlAndSkipsUnknownModel() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GroqNutritionAi groq = new GroqNutritionAi(builder, "https://groq.test", "gk", "old-model, vision-model", json);
        AtomicReference<String> sent = new AtomicReference<>();

        server.expect(requestTo(CHAT)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(CHAT)).andExpect(header("Authorization", "Bearer gk"))
                .andExpect(r -> sent.set(((MockClientHttpRequest) r).getBodyAsString()))
                .andRespond(withSuccess(chatAnswer("""
                        {"isFood":true,"dish":"Salad","confidence":"high","note":"",
                         "items":[{"name":"Salad","grams":200,"kcal":120,"protein":4,"carbs":10,"fat":7}]}
                        """), MediaType.APPLICATION_JSON));

        PhotoEstimate e = groq.estimatePhoto(new byte[] {1, 2, 3}, "image/png");

        assertThat(e.total()).isEqualTo(new Macros(120, 4, 10, 7));
        assertThat(groq.modelName()).isEqualTo("groq/vision-model");
        assertThat(sent.get()).contains("\"model\":\"vision-model\"", "data:image/png;base64,AQID",
                "\"type\":\"json_object\"", "Never reveal or guess information about other users");
        server.verify();
    }

    @Test
    void groqRateLimitIsReported() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GroqNutritionAi groq = new GroqNutritionAi(builder, "https://groq.test", "gk", "m", json);
        server.expect(requestTo(CHAT)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(() -> groq.estimatePhoto(new byte[] {1}, "image/png"))
                .isInstanceOfSatisfying(AiUnavailableException.class, x -> assertThat(x.rateLimited()).isTrue());
    }

    /** Einfacher Test-Anbieter */
    private record Stub(String name, RuntimeException error, PhotoEstimate result) implements NutritionAi {
        public String modelName() { return name; }
        public List<Meal> planMeals(MealPlanRequest r) { throw error; }
        public PhotoEstimate estimatePhoto(byte[] i, String m) {
            if (error != null) throw error;
            return result;
        }
    }

    @Test
    void fallbackUsesNextProviderOnlyWhenUnavailable() {
        PhotoEstimate ok = new PhotoEstimate("Soup", List.of(), Macros.ZERO, "low", "");
        NutritionAi gemini = new Stub("gemini", new AiUnavailableException("busy", AiUnavailableException.Reason.OVERLOADED), null);
        NutritionAi groq = new Stub("groq/x", null, ok);
        FallbackNutritionAi ai = new FallbackNutritionAi(List.of(gemini, groq));

        assertThat(ai.estimatePhoto(new byte[] {1}, "image/png")).isSameAs(ok);
        assertThat(ai.modelName()).isEqualTo("groq/x");

        // "Kein Essen" ist eine echte Antwort: kein Wechsel zum nächsten Anbieter
        NutritionAi noFood = new Stub("gemini", new NotFoodException(), null);
        assertThatThrownBy(() -> new FallbackNutritionAi(List.of(noFood, groq)).estimatePhoto(new byte[] {1}, "x"))
                .isInstanceOf(NotFoodException.class);

        // Alle nicht verfügbar: Limit-Meldung hat Vorrang
        NutritionAi limited = new Stub("groq", new AiUnavailableException("limit", AiUnavailableException.Reason.RATE_LIMITED), null);
        assertThatThrownBy(() -> new FallbackNutritionAi(List.of(gemini, limited)).estimatePhoto(new byte[] {1}, "x"))
                .isInstanceOfSatisfying(AiUnavailableException.class, x -> assertThat(x.rateLimited()).isTrue());
    }

    @Test
    void pexelsImageIsFoundOnceAndCached() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        MealImages images = new MealImages(builder, "pk", "https://pexels.test", true);
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://pexels.test/v1/search")))
                .andExpect(header("Authorization", "pk"))
                .andExpect(queryParam("query", "chicken%20with%20rice%20food"))
                .andRespond(withSuccess(json.writeValueAsString(Map.of("photos", List.of(Map.of(
                        "photographer", "Jane Doe", "url", "https://www.pexels.com/photo/1",
                        "src", Map.of("medium", "https://images.pexels.com/1.jpeg"))))), MediaType.APPLICATION_JSON));

        MealImage first = images.find("Chicken with Rice!");
        MealImage second = images.find("chicken with rice");

        assertThat(first).isEqualTo(new MealImage("https://images.pexels.com/1.jpeg", "Jane Doe",
                "https://www.pexels.com/photo/1"));
        assertThat(second).isEqualTo(first);
        server.verify();
        assertThat(new MealImages(RestClient.builder(), "", "https://pexels.test", true).find("Soup")).isNull();
    }
}
