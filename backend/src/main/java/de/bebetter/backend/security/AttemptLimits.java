package de.bebetter.backend.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Grenzen gegen automatisches Durchprobieren (alle einstellbar, z. B. limits.login-per-ip-per-minute bzw. LIMITS_LOGINPERIPPERMINUTE).
 * loginFailuresPerEmail: falsche Passwörter je E-Mail in 15 Minuten, danach Pause.
 * loginPerIpPerMinute: Login-Anfragen je IP-Adresse und Minute.
 * registrationsPerIpPerHour: neue Konten je IP-Adresse und Stunde.
 * passwordFailuresPerUser: falsche Passwörter bei Konto-Aktionen (Passwort ändern, E-Mail ändern,
 * Konto löschen) je Nutzer in 15 Minuten.
 */
@ConfigurationProperties(prefix = "limits")
public record AttemptLimits(
        Integer loginFailuresPerEmail,
        Integer loginPerIpPerMinute,
        Integer registrationsPerIpPerHour,
        Integer passwordFailuresPerUser) {

    public static final Duration FAILURE_WINDOW = Duration.ofMinutes(15);
    public static final Duration MINUTE = Duration.ofMinutes(1);
    public static final Duration HOUR = Duration.ofHours(1);

    public AttemptLimits {
        if (loginFailuresPerEmail == null) loginFailuresPerEmail = 5;
        if (loginPerIpPerMinute == null) loginPerIpPerMinute = 20;
        if (registrationsPerIpPerHour == null) registrationsPerIpPerHour = 5;
        if (passwordFailuresPerUser == null) passwordFailuresPerUser = 5;
    }
}
