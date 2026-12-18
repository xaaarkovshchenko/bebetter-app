package de.bebetter.nutrition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.bebetter.nutrition.ai.FakeNutritionAi;
import de.bebetter.nutrition.ai.MealPlanRequest;
import de.bebetter.nutrition.ai.NoMealFitsException;
import de.bebetter.nutrition.domain.Allergen;
import de.bebetter.nutrition.domain.Diet;
import de.bebetter.nutrition.domain.Ingredient;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.MealSlot;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class FakeNutritionAiTest {

    private final FakeNutritionAi ai = new FakeNutritionAi();

    private static List<MealPlanRequest.SlotTarget> fourSlots() {
        return List.of(
                new MealPlanRequest.SlotTarget(MealSlot.BREAKFAST, new Macros(600, 0, 0, 0)),
                new MealPlanRequest.SlotTarget(MealSlot.LUNCH, new Macros(800, 0, 0, 0)),
                new MealPlanRequest.SlotTarget(MealSlot.DINNER, new Macros(700, 0, 0, 0)),
                new MealPlanRequest.SlotTarget(MealSlot.SNACK, new Macros(250, 0, 0, 0)));
    }

    @Test
    void veganPlanWithoutGlutenSoyAndNutsHitsEveryMealTarget() {
        MealPlanRequest request = new MealPlanRequest(new Macros(2350, 0, 0, 0), fourSlots(), "health",
                Diet.VEGAN, EnumSet.of(Allergen.GLUTEN, Allergen.SOY, Allergen.TREE_NUTS, Allergen.PEANUTS), List.of(), 7);

        List<Meal> meals = ai.planMeals(request);

        assertThat(meals).extracting(Meal::slot)
                .containsExactly(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.DINNER, MealSlot.SNACK);
        assertThat(meals).extracting(Meal::name).containsExactly("Quinoa bowl with fruit and seeds",
                "Lentil and quinoa bowl", "Chickpea curry with rice", "Hummus with carrots and rice cakes");
        for (int i = 0; i < meals.size(); i++) {
            int target = request.slots().get(i).target().kcal();
            assertThat(meals.get(i).macros().kcal()).isBetween((int) (target * 0.9), (int) (target * 1.1));
        }
    }

    @Test
    void dislikesRemoveDishesWithThatIngredient() {
        MealPlanRequest request = new MealPlanRequest(new Macros(2350, 0, 0, 0), fourSlots(), "muscle_gain",
                Diet.OMNIVORE, EnumSet.noneOf(Allergen.class), List.of("rice", "potatoes"), 0);

        List<Meal> meals = ai.planMeals(request);

        assertThat(meals).flatExtracting(Meal::ingredients).extracting(Ingredient::name)
                .noneMatch(name -> name.toLowerCase().contains("rice") || name.toLowerCase().contains("potato"));
    }

    @Test
    void failsInsteadOfSuggestingSomethingForbidden() {
        MealPlanRequest request = new MealPlanRequest(new Macros(2000, 0, 0, 0), fourSlots(), "health",
                Diet.VEGAN, EnumSet.noneOf(Allergen.class), List.of("quinoa", "tofu"), 0);

        assertThatThrownBy(() -> ai.planMeals(request)).isInstanceOf(NoMealFitsException.class);
    }

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void language(String acceptLanguage) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", acceptLanguage);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @Test
    void writesDishesInTheLanguageOfTheRequestAndSearchesPhotosInEnglish() {
        language("de-DE,de;q=0.9");
        MealPlanRequest request = new MealPlanRequest(new Macros(2350, 0, 0, 0), fourSlots(), "health",
                Diet.VEGAN, EnumSet.of(Allergen.GLUTEN, Allergen.SOY, Allergen.TREE_NUTS, Allergen.PEANUTS), List.of(), 7);

        List<Meal> meals = ai.planMeals(request);

        assertThat(meals).extracting(Meal::name).containsExactly("Quinoa-Bowl mit Obst und Kernen",
                "Linsen-Quinoa-Bowl", "Kichererbsen-Curry mit Reis", "Hummus mit Karotten und Reiswaffeln");
        assertThat(meals).extracting(Meal::imageQuery).containsExactly("Quinoa bowl with fruit and seeds",
                "Lentil and quinoa bowl", "Chickpea curry with rice", "Hummus with carrots and rice cakes");
        assertThat(meals.get(0).preparation()).startsWith("Gekochte Quinoa erwärmen");
        assertThat(meals.get(0).ingredients()).extracting(Ingredient::name).contains("Kürbiskerne");
    }

    @Test
    void germanDislikesAlsoRemoveDishes() {
        language("de");
        MealPlanRequest request = new MealPlanRequest(new Macros(2350, 0, 0, 0), fourSlots(), "muscle_gain",
                Diet.OMNIVORE, EnumSet.noneOf(Allergen.class), List.of("reis", "kartoffel"), 0);

        assertThat(ai.planMeals(request)).flatExtracting(Meal::ingredients).extracting(Ingredient::name)
                .noneMatch(name -> name.toLowerCase().contains("reis") || name.toLowerCase().contains("kartoffel"));
    }

    @Test
    void demoPhotoEstimateInUkrainian() {
        language("uk");
        assertThat(ai.estimatePhoto(new byte[0], "image/jpeg", null).dish())
                .isEqualTo("Паста з томатним соусом (демо)");
    }
}
