package de.bebetter.nutrition.config;

import de.bebetter.nutrition.ai.FakeNutritionAi;
import de.bebetter.nutrition.ai.NutritionAi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Wählt den KI-Anbieter über AI_PROVIDER. Neue Anbieter werden nur hier ergänzt.
@Configuration
public class AiConfig {

    @Bean
    NutritionAi nutritionAi(NutritionProperties props) {
        String provider = props.aiProvider() == null ? "fake" : props.aiProvider().trim().toLowerCase();
        return switch (provider) {
            case "fake" -> new FakeNutritionAi();
            default -> throw new IllegalStateException(
                    "Unknown AI_PROVIDER '" + provider + "'. Supported in this version: fake");
        };
    }
}
