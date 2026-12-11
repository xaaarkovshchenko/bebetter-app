package de.bebetter.backend.rules;

import de.bebetter.backend.catalog.LoadType;
import java.math.BigDecimal;

/**
 * Vergleich zweier Ergebnisse derselben Übung bzw. Variante desselben Nutzers.
 *
 * <ul>
 *   <li>Zusatzgewicht (TOTAL, PER_HAND): Vergleichswert = Gewicht × (1 + Wdh ÷ 30).
 *       Verglichen wird exakt über Gewicht × (30 + Wdh), das ist derselbe Wert × 30 ohne Rundung.</li>
 *   <li>Körpergewicht: höhere Wiederholungszahl.</li>
 *   <li>Unterstützt (ASSISTED): weniger Unterstützung ist besser; bei gleicher Unterstützung
 *       mehr Wiederholungen.</li>
 * </ul>
 * Gleichstand ist nicht besser – die bisherige Bestleistung bleibt.
 */
public final class Performance {

    private Performance() {}

    public record Result(BigDecimal weight, int reps) {}

    /** Ungerundeter Vergleichswert für Übungen mit Zusatzgewicht (nur zur Anzeige/Tests). */
    public static double estimate(BigDecimal weight, int reps) {
        return weight.doubleValue() * (1 + reps / 30.0);
    }

    public static boolean better(LoadType type, Result candidate, Result best) {
        if (best == null) return true;
        if (type.weighted() && candidate.weight() != null && best.weight() != null) {
            BigDecimal c = candidate.weight().multiply(BigDecimal.valueOf(30L + candidate.reps()));
            BigDecimal b = best.weight().multiply(BigDecimal.valueOf(30L + best.reps()));
            return c.compareTo(b) > 0;
        }
        if (type == LoadType.ASSISTED && candidate.weight() != null && best.weight() != null) {
            int cmp = candidate.weight().compareTo(best.weight());
            if (cmp != 0) return cmp < 0;
            return candidate.reps() > best.reps();
        }
        return candidate.reps() > best.reps();
    }
}
