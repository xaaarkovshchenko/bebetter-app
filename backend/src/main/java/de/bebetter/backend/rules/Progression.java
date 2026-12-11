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
 * <p><b>Muskelaufbau (3 × 8–12, Doppelprogression)</b>
 * <ul>
 *   <li>12+ Wdh. und Obergrenze in allen Sätzen: Zielgewicht = letztes Gewicht × 1,05, aufgerundet
 *       auf die nächste einstellbare Stufe; Wiederholungsziel wieder 8.</li>
 *   <li>12+ Wdh. nur im besten Satz: Gewicht bleibt, Ziel 12 in allen Sätzen.</li>
 *   <li>8–11 Wdh.: Gewicht bleibt, Ziel +1.</li>
 *   <li>unter 8 Wdh.: nächstniedrigere Stufe, Ziel 8.</li>
 * </ul>
 * <p><b>Fettabbau (3 × 12–15) und Gesundheit (2 × 12–15)</b>
 * <ul>
 *   <li>15+ Wdh. und Obergrenze in allen Sätzen: kleinster Schritt nach oben, Ziel wieder 12.</li>
 *   <li>15+ Wdh. nur im besten Satz: Gewicht bleibt, Ziel 15 in allen Sätzen.</li>
 *   <li>12–14 Wdh.: Gewicht bleibt, Ziel +1.</li>
 *   <li>unter 12 Wdh.: nächstniedrigere Stufe, Ziel 12 (keine niedrigere: kleinste Stufe).</li>
 * </ul>
 * <p><b>Lange Pause</b>: liegt das letzte Ergebnis 21 Tage oder länger zurück, startet die Übung
 * mit etwa 10 % weniger Last und dem unteren Wiederholungsziel. Verpasste Trainings allein
 * ändern sonst nichts (fehlende Eingabe ≠ Leistung 0).
 * <p><b>Unterstützte Übungen</b> laufen spiegelbildlich: „schwerer“ heißt weniger Unterstützung.
 * <p><b>Körpergewicht</b>: Ziel +1 innerhalb des Bereichs; Obergrenze in allen Sätzen → schwerere
 * Variante (siehe {@link #variantMove}).
 */
public final class Progression {

    public static final int LONG_PAUSE_DAYS = 21;
    private static final BigDecimal INCREASE = new BigDecimal("1.05");
    private static final BigDecimal DECREASE = new BigDecimal("0.95");
    private static final BigDecimal PAUSE_LESS = new BigDecimal("0.9");
    private static final BigDecimal PAUSE_MORE = new BigDecimal("1.1");

    private Progression() {}

    /** Zuletzt eingetragenes Ergebnis einer Übung. */
    public record Last(BigDecimal weight, int reps, boolean allSetsTop, LocalDate date) {}

    public record Suggestion(BigDecimal weight, int repTarget) {}

    public enum VariantMove { STAY, HARDER, EASIER }

    public static boolean longPause(Last last, LocalDate planDate) {
        return ChronoUnit.DAYS.between(last.date(), planDate) >= LONG_PAUSE_DAYS;
    }

    /** Wechsel der Körpergewichts-Variante aufgrund des letzten Ergebnisses. */
    public static VariantMove variantMove(CatalogEntry e, Goal goal, Last last) {
        if (!e.bodyweight() || last == null) return VariantMove.STAY;
        RepScheme s = RepScheme.of(goal);
        if (last.reps() >= s.upper() && last.allSetsTop() && e.harderId() != null)
            return VariantMove.HARDER;
        if (last.reps() < s.lower() && e.easierId() != null)
            return VariantMove.EASIER;
        return VariantMove.STAY;
    }

    public static Suggestion next(CatalogEntry e, Goal goal, Last last, LocalDate planDate,
                                  StartWeight.Person person) {
        RepScheme s = RepScheme.of(goal);
        if (last == null) return new Suggestion(StartWeight.suggest(e, person), s.lower());
        boolean pause = longPause(last, planDate);
        return switch (e.loadType()) {
            case BODYWEIGHT -> new Suggestion(null, bodyweightTarget(s, last, pause));
            case ASSISTED -> assisted(e.steps(), goal, s, last, pause, e, person);
            case TOTAL, PER_HAND -> weighted(e.steps(), goal, s, last, pause, e, person);
        };
    }

    private static int bodyweightTarget(RepScheme s, Last last, boolean pause) {
        int r = last.reps();
        if (pause) return Math.max(1, Math.min(s.lower(), r));
        if (r >= s.upper()) return s.upper();
        return Math.min(s.upper(), r + 1);
    }

    private static Suggestion weighted(WeightSteps steps, Goal goal, RepScheme s, Last last,
                                       boolean pause, CatalogEntry e, StartWeight.Person person) {
        if (steps.isEmpty()) return new Suggestion(null, s.lower());
        if (last.weight() == null) return new Suggestion(StartWeight.suggest(e, person), s.lower());
        BigDecimal w = steps.floorOrMin(last.weight());
        int r = last.reps();
        if (pause) {
            return new Suggestion(steps.floorOrMin(last.weight().multiply(PAUSE_LESS)), s.lower());
        }
        if (r >= s.upper() && last.allSetsTop()) {
            var up = goal == Goal.MUSCLE_GAIN
                    ? steps.ceil(last.weight().multiply(INCREASE)).filter(x -> x.compareTo(w) > 0)
                    : steps.above(w);
            return up.map(x -> new Suggestion(x, s.lower()))
                    .orElse(new Suggestion(w, s.upper()));
        }
        if (r >= s.upper()) return new Suggestion(w, s.upper());
        if (r >= s.lower()) return new Suggestion(w, Math.min(s.upper(), r + 1));
        return new Suggestion(steps.below(w).orElse(steps.min()), s.lower());
    }

    private static Suggestion assisted(WeightSteps steps, Goal goal, RepScheme s, Last last,
                                       boolean pause, CatalogEntry e, StartWeight.Person person) {
        if (steps.isEmpty()) return new Suggestion(null, s.lower());
        if (last.weight() == null) return new Suggestion(StartWeight.suggest(e, person), s.lower());
        BigDecimal a = steps.ceilOrMax(last.weight());
        int r = last.reps();
        if (pause) {
            return new Suggestion(steps.ceilOrMax(last.weight().multiply(PAUSE_MORE)), s.lower());
        }
        if (r >= s.upper() && last.allSetsTop()) {
            var less = goal == Goal.MUSCLE_GAIN
                    ? steps.floor(last.weight().multiply(DECREASE)).filter(x -> x.compareTo(a) < 0)
                    : steps.below(a);
            return less.map(x -> new Suggestion(x, s.lower()))
                    .orElse(new Suggestion(a, s.upper()));
        }
        if (r >= s.upper()) return new Suggestion(a, s.upper());
        if (r >= s.lower()) return new Suggestion(a, Math.min(s.upper(), r + 1));
        return new Suggestion(steps.above(a).orElse(steps.max()), s.lower());
    }

    /** Lastart ohne Gewicht? */
    public static boolean noLoad(LoadType type) {
        return type == LoadType.BODYWEIGHT;
    }
}
