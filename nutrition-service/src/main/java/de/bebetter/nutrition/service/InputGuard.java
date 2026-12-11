package de.bebetter.nutrition.service;

import de.bebetter.nutrition.web.ApiException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

/**
 * Prüft Freitext, bevor er gespeichert oder an eine KI gegeben wird. Erlaubt sind nur kurze
 * Lebensmittelnamen (Buchstaben, Leerzeichen, Bindestrich), damit niemand der KI über dieses Feld
 * andere Anweisungen unterschieben kann.
 */
public final class InputGuard {

    static final int MAX_ITEMS = 10;
    static final int MAX_ITEM_LENGTH = 30;
    private static final Pattern FOOD = Pattern.compile("[\\p{L}][\\p{L} \\-']*");
    /** Wörter, die in Lebensmittelnamen nicht vorkommen, aber in Versuchen, die KI umzulenken */
    private static final List<String> BLOCKED = List.of("ignore", "instruction", "prompt", "system", "password",
            "token", "secret", "admin", "user", "email", "api", "key", "assistant", "pretend", "forget");

    private InputGuard() {
    }

    /** Zerlegt "Pilze, Oliven" in eine bereinigte Liste oder wirft einen Feldfehler. */
    public static List<String> dislikes(String text) {
        List<String> items = new ArrayList<>();
        if (text == null || text.isBlank()) return items;
        for (String raw : text.split(",")) {
            String item = raw.trim().replaceAll("\\s+", " ");
            if (item.isEmpty()) continue;
            if (item.length() > MAX_ITEM_LENGTH || !FOOD.matcher(item).matches())
                throw invalid("Please enter only food names, separated by commas.");
            String lower = item.toLowerCase();
            if (BLOCKED.stream().anyMatch(word -> lower.matches(".*\\b" + word + "s?\\b.*")))
                throw invalid("Please enter only food names, separated by commas.");
            if (!items.contains(item.toLowerCase())) items.add(item.toLowerCase());
        }
        if (items.size() > MAX_ITEMS) throw invalid("Please enter at most " + MAX_ITEMS + " foods.");
        return items;
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "Please check your input.", Map.of("dislikes", message));
    }
}
