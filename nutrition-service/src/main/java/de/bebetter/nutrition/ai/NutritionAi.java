package de.bebetter.nutrition.ai;

import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.PhotoEstimate;
import java.util.List;

/**
 * Austauschbare KI-Schnittstelle. Die App kennt nur diese Methoden; welcher Anbieter dahinter steckt
 * (FakeNutritionAi, später GeminiNutritionAi oder ein anderer), entscheidet AI_PROVIDER.
 */
public interface NutritionAi {

    /** Name des Modells, wird mit jedem Plan gespeichert. */
    String modelName();

    /** Schlägt je Mahlzeit ein Gericht vor, das zu den vorgegebenen Zielen passt. */
    List<Meal> planMeals(MealPlanRequest request);

    /**
     * Schätzt Gericht, Portion, kcal und Makros auf einem Foto.
     * Wirft NotFoodException, wenn auf dem Bild kein Essen zu sehen ist.
     */
    PhotoEstimate estimatePhoto(byte[] image, String mimeType);
}
