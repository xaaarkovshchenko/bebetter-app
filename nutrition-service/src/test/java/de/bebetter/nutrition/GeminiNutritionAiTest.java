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
        ai = new GeminiNutritionAi(builder, "https://gemini.test", "secret-key", "test-model", json, sleeps::add);
    }

    private final List<Long> sleeps = new java.util.ArrayList<>();

    private void expectModelList(String... names) throws Exception {
        List<java.util.Map<String, Object>> models = new java.util.ArrayList<>();
        for (String n : names) models.add(java.util.Map.of("name", "models/" + n,
                "supportedGenerationMethods", List.of("generateContent", "countTokens")));
        models.add(java.util.Map.of("name", "models/embedding-001", "supportedGenerationMethods", List.of("embedContent")));
        server.expect(requestTo("https://gemini.test/v1beta/models?pageSize=1000")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(json.writeValueAsString(java.util.Map.of("models", models)),
                        MediaType.APPLICATION_JSON));
    }

    private String wrap(String answerJson) throws Exception {
        return json.writeValueAsString(java.util.Map.of("candidates", List.of(java.util.Map.of("content",
                java.util.Map.of("parts", List.of(java.util.Map.of("text", answerJson)))))));
    }

    private void expectAnswer(String answerJson) throws Exception {
        expectAnswer(URL, answerJson);
    }

    private void expectAnswer(String url, String answerJson) throws Exception {
        server.expect(requestTo(url)).andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "secret-key"))
                .andExpect(request -> sentBody.set(((MockClientHttpRequest) request).getBodyAsString()))
                .andRespond(withSuccess(wrap(answerJson), MediaType.APPLICATION_JSON));
    }

    @Test
    void photoSendsImageWithRulesAndSchemaAndReadsEstimate() throws Exception {
        expectModelList("test-model");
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
    void photoSendsUserGramsOnlyWhenGiven() throws Exception {
        expectModelList("test-model");
        String apple = """
                {"isFood":true,"dish":"Apple","confidence":"high","note":"",
                 "items":[{"name":"Apple","grams":180,"kcal":94,"protein":0,"carbs":25,"fat":0}]}
                """;
        List<String> bodies = new java.util.ArrayList<>();
        for (int i = 0; i < 2; i++)
            server.expect(requestTo(URL))
                    .andExpect(request -> bodies.add(((MockClientHttpRequest) request).getBodyAsString()))
                    .andRespond(withSuccess(wrap(apple), MediaType.APPLICATION_JSON));

        ai.estimatePhoto(new byte[] {1}, "image/jpeg", 180);
        ai.estimatePhoto(new byte[] {1}, "image/jpeg");

        assertThat(bodies.get(0)).contains("weighs about 180 g in total");
        assertThat(bodies.get(1)).doesNotContain("weighs about");
        server.verify();
    }

    @Test
    void photoWithoutFoodIsRejected() throws Exception {
        expectModelList("test-model");
        expectAnswer("{\"isFood\":false}");
        assertThatThrownBy(() -> ai.estimatePhoto(new byte[] {1, 2, 3}, "image/png"))
                .isInstanceOf(NotFoodException.class);
    }

    @Test
    void rateLimitAndBrokenAnswersBecomeAiUnavailable() throws Exception {
        expectModelList("test-model");
        for (int i = 0; i < 3; i++) server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(() -> ai.estimatePhoto(new byte[] {1}, "image/png"))
                .isInstanceOfSatisfying(AiUnavailableException.class, e -> assertThat(e.rateLimited()).isTrue());

        server.reset();
        expectAnswer("not json");
        assertThatThrownBy(() -> ai.estimatePhoto(new byte[] {1}, "image/png"))
                .isInstanceOfSatisfying(AiUnavailableException.class, e -> assertThat(e.rateLimited()).isFalse());
    }

    @Test
    void planUsesOnlyTargetsAndPreferences() throws Exception {
        expectModelList("test-model");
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
        expectModelList("test-model");
        expectAnswer("{\"refused\":true}");
        MealPlanRequest request = new MealPlanRequest(new Macros(600, 0, 0, 0),
                List.of(new MealPlanRequest.SlotTarget(MealSlot.BREAKFAST, new Macros(600, 0, 0, 0))),
                "health", Diet.OMNIVORE, EnumSet.noneOf(Allergen.class), List.of(), 0);
        assertThatThrownBy(() -> ai.planMeals(request)).isInstanceOf(AiUnavailableException.class);
    }

    @Test
    void retriesOverloadedModelWithBackoff() throws Exception {
        expectModelList("test-model");
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        expectAnswer("{\"isFood\":true,\"dish\":\"Apple\",\"confidence\":\"high\",\"items\":["
                + "{\"name\":\"Apple\",\"grams\":150,\"kcal\":78,\"protein\":0,\"carbs\":21,\"fat\":0}]}");

        assertThat(ai.estimatePhoto(new byte[] {1}, "image/jpeg").dish()).isEqualTo("Apple");
        assertThat(sleeps).containsExactly(1000L, 3000L);
        server.verify();
    }

    @Test
    void fallsBackToAnotherFlashModelWhenModelIsMissingOrOverloaded() throws Exception {
        // test-model fehlt in der Liste; gefunden werden zwei Flash-Modelle, Bild-/TTS-Modelle werden übersprungen
        expectModelList("gemini-9-flash", "gemini-flash-latest", "gemini-9-flash-image", "gemini-9-pro");
        String latest = "https://gemini.test/v1beta/models/gemini-flash-latest:generateContent";
        String nine = "https://gemini.test/v1beta/models/gemini-9-flash:generateContent";
        for (int i = 0; i < 3; i++) server.expect(requestTo(latest)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        expectAnswer(nine, "{\"isFood\":false}");

        assertThatThrownBy(() -> ai.estimatePhoto(new byte[] {1}, "image/png")).isInstanceOf(NotFoodException.class);
        assertThat(ai.modelName()).isEqualTo("gemini-9-flash");
        server.verify();
    }

    @Test
    void allModelsOverloadedGivesOverloadedReason() throws Exception {
        expectModelList("test-model");
        for (int i = 0; i < 3; i++) server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> ai.estimatePhoto(new byte[] {1}, "image/png"))
                .isInstanceOfSatisfying(AiUnavailableException.class,
                        e -> assertThat(e.reason()).isEqualTo(AiUnavailableException.Reason.OVERLOADED));
    }

    @Test
    void missingModelIsSkippedImmediately() throws Exception {
        GeminiNutritionAi two;
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer s2 = MockRestServiceServer.bindTo(builder).build();
        two = new GeminiNutritionAi(builder, "https://gemini.test", "k", "gone-model, other-latest", json, ms -> { });
        s2.expect(requestTo("https://gemini.test/v1beta/models?pageSize=1000"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        s2.expect(requestTo("https://gemini.test/v1beta/models/gone-model:generateContent"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        s2.expect(requestTo("https://gemini.test/v1beta/models/other-latest:generateContent"))
                .andRespond(withSuccess(wrap("{\"isFood\":false}"), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> two.estimatePhoto(new byte[] {1}, "image/png")).isInstanceOf(NotFoodException.class);
        s2.verify();
    }
}
