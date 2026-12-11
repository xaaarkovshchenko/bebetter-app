package de.bebetter.backend.rules;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.LoadType;
import de.bebetter.backend.catalog.WeightSteps;
import de.bebetter.backend.domain.Goal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Nächster Vorschlag (Gewicht und Wiederholungsziel) aus dem zuletzt eingetragenen Ergebnis.
 * Reine Funktion: gleiche Eingabe → gleicher Vorschlag, daher keine Mehrfachsteigerung,
 * wenn ein Plan erneut erstellt wird.
 *
 * <p>Feste Wiederholungszahl je Ziel (Muskelaufbau 3 × 10, Fettabbau 3 × 15, Gesundheit 2 × 15).
 * Eingetragen werden nur Gewicht und erreichte Wiederholungen. Das nächste Gewicht folgt aus den
 * Wiederholungen (Beispiel Muskelaufbau, für 15er-Ziele 18 / 15 / 12):
 * <ul>
 *   <li>12+ Wdh.: deutlich steigern, letztes Gewicht × 1,075 (etwa +5 bis 10 %), aufgerundet auf
 *       die nächste einstellbare Stufe, mindestens eine Stufe.</li>
 *   <li>10–11 Wdh. (Ziel erreicht): eine Gewichtsstufe höher.</li>
 *   <li>8–9 Wdh.: gleiches Gewicht nochmal.</li>
 *   <li>unter 8 Wdh.: eine Stufe leichter (keine niedrigere: kleinste Stufe).</li>
 * </ul>
 * Gibt es keine höhere Stufe, bleibt das Gewicht. Das Wiederholungsziel ist immer die feste Zahl.
 * <p><b>Lange Pause</b>: liegt das letzte Ergebnis 21 Tage oder länger zurück, startet die Übung
 * mit etwa 10 % weniger Last. Verpasste Trainings allein ändern sonst nichts
 * (fehlende Eingabe ≠ Leistung 0).
 * <p><b>Unterstützte Übungen</b> laufen spiegelbildlich: „schwerer“ heißt weniger Unterstützung.
 * <p><b>Körpergewicht</b>: ab 12 Wdh. (bzw. 18) schwerere Variante, unter 8 (bzw. 12) leichtere
 * Variante (siehe {@link #variantMove}). Ohne passende Variante steigt das Ziel um 1 Wdh.
 */
public final class Progression {

    public static final int LONG_PAUSE_DAYS = 21;
    private static final BigDecimal JUMP = new BigDecimal("1.075");
    private static final BigDecimal JUMP_ASSIST = new BigDecimal("0.925");
    private static final BigDecimal PAUSE_LESS = new BigDecimal("0.9");
    private static final BigDecimal PAUSE_MORE = new BigDecimal("1.1");

    private Progression() {}

    /** Zuletzt eingetragenes Ergebnis einer Übung. */
    public record Last(BigDecimal weight, int reps, LocalDate date) {}

    public record Suggestion(BigDecimal weight, int repTarget) {}

    public enum VariantMove { STAY, HARDER, EASIER }

    public static boolean longPause(Last last, LocalDate planDate) {
        return ChronoUnit.DAYS.between(last.date(), planDate) >= LONG_PAUSE_DAYS;
    }

    /** Wechsel der Körpergewichts-Variante aufgrund des letzten Ergebnisses. */
    public static VariantMove variantMove(CatalogEntry e, Goal goal, Last last) {
        if (!e.bodyweight() || last == null) return VariantMove.STAY;
        RepScheme s = RepScheme.of(goal);
        if (last.reps() >= s.jump() && e.harderId() != null) return VariantMove.HARDER;
        if (last.reps() < s.keep() && e.easierId() != null) return VariantMove.EASIER;
        return VariantMove.STAY;
    }

    public static Suggestion next(CatalogEntry e, Goal goal, Last last, LocalDate planDate,
                                  StartWeight.Person person) {
        RepScheme s = RepScheme.of(goal);
        if (last == null) return new Suggestion(StartWeight.suggest(e, person), s.target());
        boolean pause = longPause(last, planDate);
        return switch (e.loadType()) {
            case BODYWEIGHT -> new Suggestion(null, bodyweightTarget(s, last, pause));
            case ASSISTED -> assisted(e.steps(), s, last, pause, e, person);
            case TOTAL, PER_HAND -> weighted(e.steps(), s, last, pause, e, person);
        };
    }

    /** Körpergewicht ohne Variantenwechsel: Ziel steigt um 1, solange das Ziel erreicht wird. */
    private static int bodyweightTarget(RepScheme s, Last last, boolean pause) {
        int r = last.reps();
        if (pause) return Math.max(1, Math.min(s.target(), r));
        if (r >= s.target()) return Math.min(r + 1, 2 * s.target());
        return s.target();
    }

    private static Suggestion weighted(WeightSteps steps, RepScheme s, Last last, boolean pause,
                                       CatalogEntry e, StartWeight.Person person) {
        if (steps.isEmpty()) return new Suggestion(null, s.target());
        if (last.weight() == null) return new Suggestion(StartWeight.suggest(e, person), s.target());
        BigDecimal w = steps.floorOrMin(last.weight());
        int r = last.reps();
        if (pause) return new Suggestion(steps.floorOrMin(last.weight().multiply(PAUSE_LESS)), s.target());
        BigDecimal next;
        if (r >= s.jump()) {
            next = steps.ceil(last.weight().multiply(JUMP)).filter(x -> x.compareTo(w) > 0)
                    .or(() -> steps.above(w)).orElse(w);
        } else if (r >= s.target()) {
            next = steps.above(w).orElse(w);
        } else if (r >= s.keep()) {
            next = w;
        } else {
            next = steps.below(w).orElse(steps.min());
        }
        return new Suggestion(next, s.target());
    }

    private static Suggestion assisted(WeightSteps steps, RepScheme s, Last last, boolean pause,
                                       CatalogEntry e, StartWeight.Person person) {
        if (steps.isEmpty()) return new Suggestion(null, s.target());
        if (last.weight() == null) return new Suggestion(StartWeight.suggest(e, person), s.target());
        BigDecimal a = steps.ceilOrMax(last.weight());
        int r = last.reps();
        if (pause) return new Suggestion(steps.ceilOrMax(last.weight().multiply(PAUSE_MORE)), s.target());
        BigDecimal next;
        if (r >= s.jump()) {
            next = steps.floor(last.weight().multiply(JUMP_ASSIST)).filter(x -> x.compareTo(a) < 0)
                    .or(() -> steps.below(a)).orElse(a);
        } else if (r >= s.target()) {
            next = steps.below(a).orElse(a);
        } else if (r >= s.keep()) {
            next = a;
        } else {
            next = steps.above(a).orElse(steps.max());
        }
        return new Suggestion(next, s.target());
    }

    /** Lastart ohne Gewicht? */
    public static boolean noLoad(LoadType type) {
        return type == LoadType.BODYWEIGHT;
    }
}
