package de.bebetter.nutrition.ai;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Sprache der KI-Texte: kommt aus dem Header Accept-Language der aktuellen Anfrage (en, de, ru, uk;
 * sonst Englisch). Die KI-Aufrufe laufen im Thread der Anfrage, daher genügt der Header; ohne Anfrage
 * (Tests, Hintergrundjobs) gilt Englisch.
 */
public final class AiLanguage {

    private static final List<String> SUPPORTED = List.of("en", "de", "ru", "uk");
    private static final Map<String, String> NAMES = Map.of("en", "English", "de", "German", "ru", "Russian",
            "uk", "Ukrainian");

    private AiLanguage() {
    }

    public static String current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            return pick(servlet.getRequest().getHeader("Accept-Language"));
        }
        return "en";
    }

    /** Englischer Name der aktuellen Sprache für die Anweisung an die KI, z. B. "German". */
    public static String currentName() {
        return NAMES.get(current());
    }

    static String pick(String header) {
        if (header == null) return "en";
        for (String part : header.split(",")) {
            String tag = part.split(";")[0].trim().toLowerCase(Locale.ROOT);
            String base = tag.contains("-") ? tag.substring(0, tag.indexOf('-')) : tag;
            if (SUPPORTED.contains(base)) return base;
        }
        return "en";
    }
}
