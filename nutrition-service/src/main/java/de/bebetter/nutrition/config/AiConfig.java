package de.bebetter.nutrition.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.bebetter.nutrition.ai.FakeNutritionAi;
import de.bebetter.nutrition.ai.FallbackNutritionAi;
import de.bebetter.nutrition.ai.GroqNutritionAi;
import de.bebetter.nutrition.ai.GeminiNutritionAi;
import de.bebetter.nutrition.ai.NutritionAi;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Wählt den KI-Anbieter über AI_PROVIDER:
 * auto (Standard) = Gemini (wenn GEMINI_API_KEY), dahinter Groq (wenn GROQ_API_KEY), ohne Keys Platzhalter;
 * gemini; groq; fake.
 * Neue Anbieter werden nur hier ergänzt.
 */
@Configuration
public class AiConfig {

    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean
    NutritionAi nutritionAi(NutritionProperties props, RestClient.Builder builder, ObjectMapper json,
                            @Value("${GEMINI_API_KEY:}") String geminiKey,
                            @Value("${GEMINI_MODEL:gemini-flash-latest,gemini-flash-lite-latest}") String geminiModels,
                            @Value("${GEMINI_BASE_URL:https://generativelanguage.googleapis.com}") String geminiUrl,
                            @Value("${GROQ_API_KEY:}") String groqKey,
                            @Value("${GROQ_MODEL:meta-llama/llama-4-scout-17b-16e-instruct,meta-llama/llama-4-maverick-17b-128e-instruct}") String groqModels,
                            @Value("${GROQ_BASE_URL:https://api.groq.com}") String groqUrl) {
        String provider = props.aiProvider() == null ? "auto" : props.aiProvider().trim().toLowerCase();
        boolean hasGemini = geminiKey != null && !geminiKey.isBlank();
        boolean hasGroq = groqKey != null && !groqKey.isBlank();
        List<NutritionAi> chain = new ArrayList<>();
        switch (provider) {
            case "fake" -> { }
            case "gemini" -> {
                if (!hasGemini) throw new IllegalStateException("AI_PROVIDER=gemini needs GEMINI_API_KEY");
                chain.add(gemini(builder, geminiUrl, geminiKey, geminiModels, json));
            }
            case "groq" -> {
                if (!hasGroq) throw new IllegalStateException("AI_PROVIDER=groq needs GROQ_API_KEY");
                chain.add(groq(builder, groqUrl, groqKey, groqModels, json));
            }
            case "auto" -> {
                // Gemini zuerst, Groq als Ausweich-KI; ohne Keys Demo-Daten
                if (hasGemini) chain.add(gemini(builder, geminiUrl, geminiKey, geminiModels, json));
                if (hasGroq) chain.add(groq(builder, groqUrl, groqKey, groqModels, json));
            }
            default -> throw new IllegalStateException(
                    "Unknown AI_PROVIDER '" + provider + "'. Use auto, gemini, groq or fake");
        }
        if (chain.isEmpty()) {
            log.info("AI provider: fake (demo data, no AI key)");
            return new FakeNutritionAi();
        }
        log.info("AI providers in order: {}", chain.stream().map(NutritionAi::modelName).toList());
        return chain.size() == 1 ? chain.get(0) : new FallbackNutritionAi(chain);
    }

    private static RestClient.Builder timeouts(RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(25));
        return builder.clone().requestFactory(factory);
    }

    private static NutritionAi gemini(RestClient.Builder b, String url, String key, String models, ObjectMapper json) {
        return new GeminiNutritionAi(timeouts(b), url, key.trim(), models, json);
    }

    private static NutritionAi groq(RestClient.Builder b, String url, String key, String models, ObjectMapper json) {
        return new GroqNutritionAi(timeouts(b), url, key.trim(), models, json);
    }
}
