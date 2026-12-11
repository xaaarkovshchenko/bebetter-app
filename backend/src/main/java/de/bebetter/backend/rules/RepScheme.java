package de.bebetter.backend.rules;

import de.bebetter.backend.domain.Goal;

/** Sätze und Wiederholungsbereich je Trainingsziel (bleiben über die Wochen gleich). */
public record RepScheme(int sets, int lower, int upper) {

    public static RepScheme of(Goal goal) {
        return switch (goal) {
            case MUSCLE_GAIN -> new RepScheme(3, 8, 12);
            case FAT_LOSS -> new RepScheme(3, 12, 15);
            case HEALTH -> new RepScheme(2, 12, 15);
        };
    }

    public String range() {
        return lower + "-" + upper;
    }
}
