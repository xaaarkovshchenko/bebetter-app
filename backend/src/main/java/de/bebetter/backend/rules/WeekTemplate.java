package de.bebetter.backend.rules;

import de.bebetter.backend.domain.FitnessLevel;
import java.util.List;

/**
 * Aufbau der drei Trainingstage (Ganzkörper, jede große Muskelgruppe mindestens 2× pro Woche,
 * vgl. Schoenfeld et al. 2016 und ACSM Position Stand 2009).
 * Die ersten fünf Plätze sind der Kern; weitere Plätze kommen je nach Übungsanzahl dazu.
 */
public final class WeekTemplate {

    public static final List<String> LABELS = List.of("A", "B", "C");

    /** Muskelgruppen-Codes wie in der Tabelle uebung. */
    public static final List<String> MUSCLE_GROUPS = List.of(
            "quads", "glutes_hamstrings", "chest", "back", "shoulders", "biceps", "triceps", "core");

    private static final List<List<String>> DAYS = List.of(
            List.of("quads", "chest", "back", "shoulders", "biceps",
                    "triceps", "glutes_hamstrings"),
            List.of("glutes_hamstrings", "chest", "back", "shoulders", "core",
                    "biceps", "quads"),
            List.of("quads", "chest", "back", "triceps", "core",
                    "shoulders", "glutes_hamstrings"));

    public static final int MIN_EXERCISES = 4;
    public static final int MAX_EXERCISES = 7;

    private WeekTemplate() {}

    /**
     * Übungen pro Einheit. Einzige Stelle, an der die Anzahl festgelegt wird:
     * Anfänger 5, Fortgeschrittene 6 (mehr Wochenvolumen).
     */
    public static int exercisesPerSession(FitnessLevel level) {
        return level == FitnessLevel.ADVANCED ? 6 : 5;
    }

    /** Muskelgruppen eines Tages (0 = A, 1 = B, 2 = C) bei count Übungen. */
    public static List<String> slots(int day, int count) {
        int n = Math.max(MIN_EXERCISES, Math.min(MAX_EXERCISES, count));
        return DAYS.get(day).subList(0, n);
    }
}
