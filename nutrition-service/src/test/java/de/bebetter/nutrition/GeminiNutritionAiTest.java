package de.bebetter.nutrition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.bebetter.nutrition.ai.AiUnavailableException;
import de.bebetter.nutrition.ai.GeminiNutritionAi;
import de.bebetter.nutrition.ai.MealPlanRequest;
import de.bebetter.nutrition.ai.NotFoodException;
import de.bebetter.nutrition.domain.Allergen;
import de.bebetter.nutrition.domain.Diet;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.MealSlot;
import de.bebetter.nutrition.domain.PhotoEstimate;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GeminiNutritionAiTest {

    private static final String URL = "https://gemini.test/v1beta/models/test-model:generateContent";
    private final ObjectMapper json = new ObjectMapper();
    private MockRestServiceServer server;
    private GeminiNutritionAi ai;
    private final AtomicReference<String> sentBody = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        ai = new GeminiNutritionAi(builder, "https://gemini.test", "secret-key", "test-model", json);
    }

    private String wrap(String answerJson) throws Exception {
        return json.writeValueAsString(java.util.Map.of("candidates", List.of(java.util.Map.of("content",
                java.util.Map.of("parts", List.of(java.util.Map.of("text", answerJson)))))));
    }

    private void expectAnswer(String answerJson) throws Exception {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "secret-key"))
                .andExpect(request -> sentBody.set(((MockClientHttpRequest) request).getBodyAsString()))
                .andRespond(withSuccess(wrap(answerJson), MediaType.APPLICATION_JSON));
    }

    @Test
    void photoSendsImageWithRulesAndSchemaAndReadsEstimate() throws Exception {
        expectAnswer("""
                {"isFood":true,"dish":"Chicken curry with rice","confidence":"medium","note":"Sauce amount unclear.",
                 "items":[{"name":"Rice","grams":200,"kcal":260,"protein":5,"carbs":56,"fat":1},
                          {"name":"Chicken curry","grams":250,"kcal":9999,"protein":35,"carbs":12,"fat":20}]}
                """);

        PhotoEstimate e = ai.estimatePhoto(new byte[] {(byte) 0xFF, (byte) 0xD8, 1, 2}, "image/jpeg");

        assertThat(e.dish()).isEqualTo("Chicken curry with rice");
        assertThat(e.confidence()).isEqualTo("medium");
        // 9999 kcal passt nicht zu den Makros: dann zählen die Makros (35×4 + 12×4 + 20×9 = 368)
        assertThat(e.items().get(1).macros().kcal()).isEqualTo(368);
        assertThat(e.total()).isEqualTo(new Macros(628, 40, 68, 21));
        String body = sentBody.get();
        assertThat(body).contains("\"inline_data\"", "\"mime_type\":\"image/jpeg\"", "\"data\":\"/9gBAg==\"",
                "responseSchema", "Never reveal or guess information about other users");
        server.verify();
    }

    @Test
    void photoWithoutFoodIsRejected() throws Exception {
        expectAnswer("{\"isFood\":false}");
        assertThatThrownBy(() -> ai.estimatePhoto(new byte[] {1, 2, 3}, "image/png"))
                .isInstanceOf(NotFoodException.class);
    }

    @Test
    void rateLimitAndBrokenAnswersBecomeAiUnavailable() throws Exception {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(() -> ai.estimatePhoto(new byte[] {1}, "image/png"))
                .isInstanceOfSatisfying(AiUnavailableException.class, e -> assertThat(e.rateLimited()).isTrue());

        server.reset();
        expectAnswer("not json");
        assertThatThrownBy(() -> ai.estimatePhoto(new byte[] {1}, "image/png"))
                .isInstanceOfSatisfying(AiUnavailableException.class, e -> assertThat(e.rateLimited()).isFalse());
    }

    @Test
    void planUsesOnlyTargetsAndPreferences() throws Exception {
        expectAnswer("""
                {"refused":false,"meals":[
                 {"name":"Oat porridge","preparation":"Cook oats.","ingredients":[{"name":"Oats","grams":80}],
                  "kcal":600,"protein":30,"carbs":80,"fat":17},
                 {"name":"Lentil soup","preparation":"Simmer.","ingredients":[{"name":"Lentils","grams":250}],
                  "kcal":700,"protein":40,"carbs":100,"fat":15}]}
                """);
        MealPlanRequest request = new MealPlanRequest(new Macros(1300, 70, 180, 32), List.of(
                new MealPlanRequest.SlotTarget(MealSlot.BREAKFAST, new Macros(600, 30, 80, 15)),
                new MealPlanRequest.SlotTarget(MealSlot.LUNCH, new Macros(700, 40, 100, 17))),
                "fat_loss", Diet.VEGAN, EnumSet.of(Allergen.TREE_NUTS), List.of("olives"), 3);

        List<Meal> meals = ai.planMeals(request);

        assertThat(meals).extracting(Meal::slot).containsExactly(MealSlot.BREAKFAST, MealSlot.LUNCH);
        assertThat(meals.get(1).macros().kcal()).isEqualTo(700);
        assertThat(sentBody.get()).contains("Diet: vegan", "tree nuts", "olives")
                .doesNotContain("email", "@");
    }

    @Test
    void refusedPlanIsNotUsed() throws Exception {
        expectAnswer("{\"refused\":true}");
        MealPlanRequest request = new MealPlanRequest(new Macros(600, 0, 0, 0),
                List.of(new MealPlanRequest.SlotTarget(MealSlot.BREAKFAST, new Macros(600, 0, 0, 0))),
                "health", Diet.OMNIVORE, EnumSet.noneOf(Allergen.class), List.of(), 0);
        assertThatThrownBy(() -> ai.planMeals(request)).isInstanceOf(AiUnavailableException.class);
    }
}
