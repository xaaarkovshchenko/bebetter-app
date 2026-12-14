package de.bebetter.backend.rules;

import java.math.BigDecimal;

/**
 * Geschätzter Kalorienverbrauch einer Übung (Schätzung, etwa ±20 %), denn die Übungsdaten
 * enthalten keine Kalorienwerte und die App misst keine Trainingszeit.
 *
 * <p>Formel: kcal = MET × Körpergewicht (kg) × Dauer (h).
 * MET-Werte aus dem 2024 Adult Compendium of Physical Activities (Herrmann et al., 2024):
 * <ul>
 *   <li>5,0 – Krafttraining mit großen Muskelgruppen (Kniebeuge, Kreuzheben, Rudern; Code 02052)</li>
 *   <li>3,5 – Krafttraining, mehrere Übungen, 8–15 Wdh. (Code 02054) für alle übrigen Übungen</li>
 * </ul>
 * Dauer je Satz: 3 Sekunden je Wiederholung plus 90 Sekunden Pause.
 */
public final class CalorieEstimate {

    static final double MET_LARGE = 5.0;
    static final double MET_DEFAULT = 3.5;
    static final int SECONDS_PER_REP = 3;
    static final int REST_SECONDS = 90;

    private CalorieEstimate() {}

    /** MET je Muskelgruppe des Katalogs. */
    public static double met(String muscleGroup) {
        if (muscleGroup == null) return MET_DEFAULT;
        return switch (muscleGroup) {
            case "quads", "glutes_hamstrings", "back" -> MET_LARGE;
            default -> MET_DEFAULT;
        };
    }

    /** Geschätzte Minuten für alle Sätze einer Übung. */
    public static double minutes(int sets, int reps) {
        if (sets <= 0 || reps <= 0) return 0;
        return sets * (reps * SECONDS_PER_REP + REST_SECONDS) / 60.0;
    }

    /** Geschätzte kcal, gerundet; null, wenn Körpergewicht oder Sätze fehlen. */
    public static Integer kcal(String muscleGroup, int sets, int reps, BigDecimal bodyKg) {
        if (bodyKg == null || bodyKg.signum() <= 0 || sets <= 0 || reps <= 0) return null;
        double hours = minutes(sets, reps) / 60.0;
        return (int) Math.round(met(muscleGroup) * bodyKg.doubleValue() * hours);
    }
}
