package de.bebetter.backend.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import java.util.Set;
import org.springframework.web.servlet.LocaleResolver;

/**
 * Sprache der Adminseiten: zuerst die in der Admin-Session gemerkte Sprache (aus dem Konto oder
 * dem Umschalter), sonst die erste unterstützte Sprache aus Accept-Language, sonst Englisch.
 * Die JSON-API ist zustandslos und bekommt so weiter Englisch bzw. die Browser-Sprache.
 */
public class AdminLocaleResolver implements LocaleResolver {

    public static final String SESSION_KEY = "adminLang";
    public static final Set<String> LANGUAGES = Set.of("en", "de", "ru", "uk");

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null && session.getAttribute(SESSION_KEY) instanceof String lang
                && LANGUAGES.contains(lang))
            return Locale.forLanguageTag(lang);
        String header = request.getHeader("Accept-Language");
        if (header != null) {
            for (String part : header.split(",")) {
                String code = part.split(";")[0].trim().toLowerCase(Locale.ROOT).split("-")[0];
                if (LANGUAGES.contains(code)) return Locale.forLanguageTag(code);
            }
        }
        return Locale.ENGLISH;
    }

    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        String code = locale == null ? null : locale.getLanguage();
        if (code != null && LANGUAGES.contains(code))
            request.getSession().setAttribute(SESSION_KEY, code);
    }
}
