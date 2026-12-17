package de.bebetter.backend.telegram;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class TelegramConfig {

    /** Ohne Token wird die API nie aufgerufen (TelegramPoller und Erinnerungen prüfen enabled()). */
    @Bean
    TelegramApi telegramApi(RestClient.Builder builder, TelegramProperties props) {
        return new HttpTelegramApi(builder, props.botToken() == null ? "" : props.botToken().trim());
    }
}
