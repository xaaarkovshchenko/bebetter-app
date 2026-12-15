package de.bebetter.backend.media;

import java.util.List;
import java.util.Locale;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Sprache der aktuellen Anfrage aus dem Header Accept-Language (en, de, ru oder uk; sonst en). */
public final class RequestLanguage {

    static final List<String> SUPPORTED = List.of("en", "de", "ru", "uk");

    private RequestLanguage() {}

    public static String current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            return pick(servlet.getRequest().getHeader("Accept-Language"));
        }
        return "en";
    }

    /** Erste unterstützte Sprache des Headers, z. B. "de-DE,de;q=0.9" -> "de". */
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
