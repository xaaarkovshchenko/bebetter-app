package de.bebetter.nutrition.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.bebetter.nutrition.ai.FakeNutritionAi;
import de.bebetter.nutrition.ai.GeminiNutritionAi;
import de.bebetter.nutrition.ai.NutritionAi;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Wählt den KI-Anbieter über AI_PROVIDER:
 * auto (Standard) = Gemini, wenn GEMINI_API_KEY gesetzt ist, sonst Platzhalter; gemini; fake.
 * Neue Anbieter werden nur hier ergänzt.
 */
@Configuration
public class AiConfig {

    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean
    NutritionAi nutritionAi(NutritionProperties props, RestClient.Builder builder, ObjectMapper json,
                            @Value("${GEMINI_API_KEY:}") String apiKey,
                            @Value("${GEMINI_MODEL:gemini-flash-latest,gemini-flash-lite-latest}") String model,
                            @Value("${GEMINI_BASE_URL:https://generativelanguage.googleapis.com}") String baseUrl) {
        String provider = props.aiProvider() == null ? "auto" : props.aiProvider().trim().toLowerCase();
        boolean hasKey = apiKey != null && !apiKey.isBlank();
        if (provider.equals("auto")) provider = hasKey ? "gemini" : "fake";
        return switch (provider) {
            case "fake" -> {
                log.info("AI provider: fake (demo data, no AI key)");
                yield new FakeNutritionAi();
            }
            case "gemini" -> {
                if (!hasKey) throw new IllegalStateException("AI_PROVIDER=gemini needs GEMINI_API_KEY");
                SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
                factory.setConnectTimeout(Duration.ofSeconds(5));
                factory.setReadTimeout(Duration.ofSeconds(25));
                log.info("AI provider: gemini ({})", model);
                yield new GeminiNutritionAi(builder.clone().requestFactory(factory), baseUrl, apiKey.trim(),
                        model.trim(), json);
            }
            default -> throw new IllegalStateException(
                    "Unknown AI_PROVIDER '" + provider + "'. Use auto, gemini or fake");
        };
    }
}
