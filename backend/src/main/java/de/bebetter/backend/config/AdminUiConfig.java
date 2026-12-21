package de.bebetter.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;

/** Sprache der Thymeleaf-Adminseiten (messages/admin*.properties). */
@Configuration
public class AdminUiConfig {

    @Bean
    LocaleResolver localeResolver() {
        return new AdminLocaleResolver();
    }
}
