package de.bebetter.backend.rules;

import de.bebetter.backend.domain.Goal;

/**
 * Sätze und feste Wiederholungszahl je Trainingsziel (bleiben über die Wochen gleich).
 * Aus der Zielzahl folgen die Grenzen für die Gewichtsanpassung:
 * {@link #keep()} = 80 % (darunter leichter), {@link #jump()} = 120 % (ab hier deutlich schwerer).
 */
public record RepScheme(int sets, int target) {

    public static RepScheme of(Goal goal) {
        return switch (goal) {
            case MUSCLE_GAIN -> new RepScheme(3, 10);
            case FAT_LOSS -> new RepScheme(3, 15);
            case HEALTH -> new RepScheme(2, 15);
        };
    }

    /** Untere Grenze: weniger Wiederholungen → eine Stufe leichter (10 → 8, 15 → 12). */
    public int keep() {
        return (int) Math.round(target * 0.8);
    }

    /** Ab hier deutlich steigern (10 → 12, 15 → 18). */
    public int jump() {
        return (int) Math.round(target * 1.2);
    }

    /** Text für plan_uebung.wiederholungen (früher Bereich wie "8-12", jetzt die Zielzahl). */
    public String range() {
        return String.valueOf(target);
    }
}
