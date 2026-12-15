package de.bebetter.nutrition;

import static org.assertj.core.api.Assertions.assertThat;

import de.bebetter.nutrition.ai.AiLanguage;
import de.bebetter.nutrition.ai.AiRules;
import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.MealSlot;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class AiLanguageTest {

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void request(String acceptLanguage) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (acceptLanguage != null) request.addHeader("Accept-Language", acceptLanguage);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @Test
    void defaultsToEnglishWithoutRequest() {
        assertThat(AiLanguage.current()).isEqualTo("en");
        assertThat(AiRules.systemInstruction()).contains("Answer in English.");
    }

    @Test
    void usesTheLanguageOfTheRequest() {
        request("ru-RU,ru;q=0.9,en;q=0.8");
        assertThat(AiLanguage.current()).isEqualTo("ru");
        assertThat(AiRules.systemInstruction()).contains("Answer in Russian.").doesNotContain("%LANGUAGE%");
        request("fr-FR, uk;q=0.5");
        assertThat(AiLanguage.currentName()).isEqualTo("Ukrainian");
        request("fr-FR");
        assertThat(AiLanguage.current()).isEqualTo("en");
    }

    @Test
    void imageQueryPrefersTheEnglishName() {
        Meal meal = new Meal(null, MealSlot.LUNCH, "Куриная грудка с рисом", List.of(), "", null, null, "Chicken with rice");
        assertThat(meal.imageQuery()).isEqualTo("Chicken with rice");
        assertThat(new Meal(null, MealSlot.LUNCH, "Soup", List.of(), "", null).imageQuery()).isEqualTo("Soup");
    }
}
