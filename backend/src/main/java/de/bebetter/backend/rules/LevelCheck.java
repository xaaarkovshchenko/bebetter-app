package de.bebetter.backend.rules;

import de.bebetter.backend.catalog.LoadType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Prüft, ob ein Anfänger den Wechsel auf „Fortgeschritten“ vorgeschlagen bekommt.
 *
 * <p>Regel (mit Andrii abgestimmt): Vorschlag, wenn
 * <ol>
 *   <li>das erste Training mindestens {@value #MIN_WEEKS} Wochen her ist,</li>
 *   <li>mindestens {@value #MIN_TRAININGS} Trainingstage eingetragen sind und</li>
 *   <li>in den letzten {@value #WINDOW_WEEKS} Wochen bei weniger als der Hälfte der trainierten
 *       Übungen eine neue Bestleistung gelang (der Anfängerfortschritt flacht ab).</li>
 * </ol>
 *
 * <p>Gezählt wird je Variantenkette (z. B. Knie-Liegestütz → Liegestütz). Als gesteigert gilt
 * eine Übung, wenn sie im Zeitfenster eine schwerere Variante erreicht oder mit derselben
 * Variante die bisherige Bestleistung übertrifft ({@link Performance#better}). Vergleichswert ist
 * die Bestleistung vor dem Zeitfenster; gibt es keine, das erste Ergebnis im Zeitfenster.
 * Übungen mit nur einem Ergebnis insgesamt zählen nicht mit.
 */
public final class LevelCheck {

    public static final int MIN_WEEKS = 12;
    public static final int MIN_TRAININGS = 24;
    public static final int WINDOW_WEEKS = 4;

    private LevelCheck() {}

    /**
     * Ein Trainingsergebnis.
     *
     * @param chainId Wurzel der Variantenkette
     * @param step    Stufe in der Kette (0 = leichteste Variante)
     */
    public record Entry(String chainId, int step, LoadType type, LocalDate date,
                        BigDecimal weight, int reps) {}

    /**
     * @param weeks      volle Wochen seit dem ersten Training
     * @param trainings  Anzahl Trainingstage
     * @param checked    Übungen, die in den letzten 4 Wochen trainiert und vergleichbar waren
     * @param progressed davon mit neuer Bestleistung
     */
    public record Outcome(boolean suggest, int weeks, int trainings, int checked, int progressed) {}

    /** @param entries Ergebnisse eines Nutzers, nach Datum aufsteigend sortiert */
    public static Outcome check(List<Entry> all, LocalDate today) {
        List<Entry> entries = all.stream().filter(e -> !e.date().isAfter(today)).toList();
        if (entries.isEmpty()) return new Outcome(false, 0, 0, 0, 0);

        LocalDate first = entries.get(0).date();
        int weeks = (int) (ChronoUnit.DAYS.between(first, today) / 7);
        int trainings = (int) entries.stream().map(Entry::date).distinct().count();
        LocalDate windowStart = today.minusWeeks(WINDOW_WEEKS);

        Map<String, Entry> bestBefore = new HashMap<>();
        Map<String, List<Entry>> inWindow = new LinkedHashMap<>();
        for (Entry e : entries) {
            if (e.date().isAfter(windowStart)) {
                inWindow.computeIfAbsent(e.chainId(), k -> new java.util.ArrayList<>()).add(e);
            } else {
                bestBefore.merge(e.chainId(), e, (old, neu) -> higher(neu, old) ? neu : old);
            }
        }

        int checked = 0;
        int progressed = 0;
        for (var chain : inWindow.entrySet()) {
            List<Entry> recent = chain.getValue();
            Entry base = bestBefore.get(chain.getKey());
            int from = 0;
            if (base == null) {
                if (recent.size() < 2) continue;   // nichts zu vergleichen
                base = recent.get(0);
                from = 1;
            }
            checked++;
            for (Entry e : recent.subList(from, recent.size())) {
                if (higher(e, base)) {
                    progressed++;
                    break;
                }
            }
        }

        boolean suggest = weeks >= MIN_WEEKS && trainings >= MIN_TRAININGS
                && checked > 0 && progressed * 2 < checked;
        return new Outcome(suggest, weeks, trainings, checked, progressed);
    }

    /** Schwerere Variante oder bessere Leistung in derselben Variante. */
    static boolean higher(Entry candidate, Entry best) {
        if (candidate.step() != best.step()) return candidate.step() > best.step();
        return Performance.better(candidate.type(),
                new Performance.Result(candidate.weight(), candidate.reps()),
                new Performance.Result(best.weight(), best.reps()));
    }
}
