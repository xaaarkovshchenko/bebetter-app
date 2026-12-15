package de.bebetter.nutrition.ai;

import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.PhotoEstimate;
import java.util.List;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Probiert mehrere KI-Anbieter der Reihe nach (z. B. Gemini, dann Groq). Der nächste kommt nur dran,
 * wenn der vorige nicht verfügbar ist; "kein Essen auf dem Foto" ist eine gültige Antwort und bleibt.
 */
public class FallbackNutritionAi implements NutritionAi {

    private static final Logger log = LoggerFactory.getLogger(FallbackNutritionAi.class);

    private final List<NutritionAi> providers;
    private volatile String lastUsed;

    public FallbackNutritionAi(List<NutritionAi> providers) {
        if (providers.isEmpty()) throw new IllegalArgumentException("At least one AI provider is needed");
        this.providers = List.copyOf(providers);
        this.lastUsed = providers.get(0).modelName();
    }

    @Override
    public String modelName() {
        return lastUsed;
    }

    @Override
    public List<Meal> planMeals(MealPlanRequest request) {
        return first(ai -> ai.planMeals(request));
    }

    @Override
    public PhotoEstimate estimatePhoto(byte[] image, String mimeType, Integer grams) {
        return first(ai -> ai.estimatePhoto(image, mimeType, grams));
    }

    private <T> T first(Function<NutritionAi, T> task) {
        AiUnavailableException failure = null;
        for (NutritionAi ai : providers) {
            try {
                T result = task.apply(ai);
                lastUsed = ai.modelName();
                return result;
            } catch (AiUnavailableException e) {
                log.warn("AI provider {} unavailable ({}), trying next", ai.modelName(), e.reason());
                // Ein Limit ist für den Nutzer die genauere Meldung als "überlastet"
                if (failure == null || e.rateLimited()) failure = e;
            }
        }
        throw failure;
    }
}
