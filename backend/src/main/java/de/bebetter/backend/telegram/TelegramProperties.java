package de.bebetter.backend.telegram;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Einstellungen des Telegram-Bots (application.yml, Präfix telegram).
 * Ohne botToken ist der Bot aus: kein Abruf bei Telegram, die App zeigt "nicht eingerichtet".
 * polling false: keine Nachrichten abholen (Tests), Erinnerungen und Verbinden-Link bleiben an.
 */
@ConfigurationProperties(prefix = "telegram")
public record TelegramProperties(String botToken, String botUsername, String nutritionUrl, String appUrl,
                                 Boolean polling) {

    public boolean enabled() {
        return botToken != null && !botToken.isBlank() && botUsername != null && !botUsername.isBlank();
    }

    public boolean pollingEnabled() {
        return enabled() && !Boolean.FALSE.equals(polling);
    }

    /** Adresse der Website für Telegram-Knöpfe; Telegram verlangt https, sonst null. */
    public String webAppUrl() {
        if (appUrl == null) return null;
        String url = appUrl.trim().replaceAll("/+$", "");
        return url.startsWith("https://") ? url : null;
    }

    /** Name ohne führendes @. */
    public String username() {
        return botUsername == null ? "" : botUsername.replaceFirst("^@", "");
    }
}
