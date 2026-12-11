package de.bebetter.backend.rules;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.LoadType;
import de.bebetter.backend.domain.FitnessLevel;
import de.bebetter.backend.domain.Gender;
import de.bebetter.backend.domain.Goal;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Personalisierter Ausgangsvorschlag für Übungen ohne eigenes Nutzerergebnis.
 *
 * <pre>
 * wirksame Masse = Körpergewicht, korrigiert über den BMI:
 *     BMI &gt; 25   → Gewicht bei BMI 25 + halber Überschuss (Fettmasse trägt wenig zur Kraft bei)
 *     BMI &lt; 18,5 → Körpergewicht × 0,9
 * Kraftfaktor = Niveau × Geschlecht × Alter × Ziel
 *     Niveau:     Anfänger 1,0 · Fortgeschritten 1,4
 *     Geschlecht: männlich 1,0 · divers 0,8 · weiblich 0,65
 *     Alter:      &lt;18 0,85 · 18–39 1,0 · 40–49 0,95 · 50–59 0,9 · 60–69 0,8 · ≥70 0,7
 *     Ziel:       Muskelaufbau 1,0 · Fettabbau 0,85 · Gesundheit 0,8 (mehr Wiederholungen)
 * Zusatzgewicht (TOTAL/PER_HAND) = wirksame Masse × Startfaktor der Übung × Kraftfaktor,
 *     abgerundet auf die nächste einstellbare Stufe (vorsichtig), mindestens die kleinste Stufe
 * Unterstützung (ASSISTED)       = wirksame Masse × Startfaktor ÷ Kraftfaktor,
 *     aufgerundet auf die nächste Stufe (mehr Hilfe = vorsichtig), höchstens die größte Stufe
 * </pre>
 * Die Werte sind Schätzungen; nach dem ersten eingetragenen Ergebnis gilt nur noch die
 * Fortschrittslogik.
 */
public final class StartWeight {

    private static final MathContext MC = MathContext.DECIMAL64;

    private StartWeight() {}

    public record Person(int age, Gender gender, int heightCm, BigDecimal weightKg,
                         FitnessLevel level, Goal goal) {}

    public static BigDecimal effectiveMass(int heightCm, BigDecimal weightKg) {
        BigDecimal m = BigDecimal.valueOf(heightCm).movePointLeft(2);
        BigDecimal m2 = m.multiply(m);
        BigDecimal bmi = weightKg.divide(m2, MC);
        if (bmi.compareTo(new BigDecimal("25")) > 0) {
            BigDecimal reference = m2.multiply(new BigDecimal("25"));
            return reference.add(weightKg.subtract(reference).multiply(new BigDecimal("0.5")));
        }
        if (bmi.compareTo(new BigDecimal("18.5")) < 0) {
            return weightKg.multiply(new BigDecimal("0.9"));
        }
        return weightKg;
    }

    public static BigDecimal strengthFactor(Person p) {
        BigDecimal level = p.level() == FitnessLevel.ADVANCED ? new BigDecimal("1.4") : BigDecimal.ONE;
        BigDecimal gender = switch (p.gender()) {
            case MALE -> BigDecimal.ONE;
            case DIVERSE -> new BigDecimal("0.8");
            case FEMALE -> new BigDecimal("0.65");
        };
        int a = p.age();
        BigDecimal age = a < 18 ? new BigDecimal("0.85")
                : a < 40 ? BigDecimal.ONE
                : a < 50 ? new BigDecimal("0.95")
                : a < 60 ? new BigDecimal("0.9")
                : a < 70 ? new BigDecimal("0.8")
                : new BigDecimal("0.7");
        BigDecimal goal = switch (p.goal()) {
            case MUSCLE_GAIN -> BigDecimal.ONE;
            case FAT_LOSS -> new BigDecimal("0.85");
            case HEALTH -> new BigDecimal("0.8");
        };
        return level.multiply(gender).multiply(age).multiply(goal);
    }

    /** Rechnerischer Wert vor dem Runden auf Gewichtsstufen (null bei Körpergewicht). */
    public static BigDecimal raw(CatalogEntry e, Person p) {
        if (e.bodyweight() || e.startFactor() == null) return null;
        BigDecimal base = effectiveMass(p.heightCm(), p.weightKg()).multiply(e.startFactor());
        BigDecimal strength = strengthFactor(p);
        return e.loadType() == LoadType.ASSISTED
                ? base.divide(strength, MC)
                : base.multiply(strength);
    }

    /** Einstellbarer Ausgangsvorschlag (null bei Körpergewicht). */
    public static BigDecimal suggest(CatalogEntry e, Person p) {
        BigDecimal raw = raw(e, p);
        if (raw == null || e.steps().isEmpty()) return null;
        return e.loadType() == LoadType.ASSISTED
                ? e.steps().ceilOrMax(raw)
                : e.steps().floorOrMin(raw.setScale(2, RoundingMode.HALF_UP));
    }
}
