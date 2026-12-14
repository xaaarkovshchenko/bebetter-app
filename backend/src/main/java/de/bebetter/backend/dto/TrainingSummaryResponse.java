package de.bebetter.backend.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * „Training in numbers“ auf der Profilseite, alles seit der Registrierung.
 * trainings: Tage mit mindestens einem Ergebnis. longestStreak: längste Folge voller Wochen
 * (gleiche Regel wie die Serie auf der Startseite). weeksWithBeBetter: angefangene Wochen seit der
 * Registrierung. volumeKg: Summe Gewicht × Wiederholungen × Sätze der Übungen mit Zusatzgewicht
 * (Kurzhanteln je Hand doppelt), eine Schätzung. favorites: Lieblingsübungen (Stern).
 */
public record TrainingSummaryResponse(int trainings, int longestStreak, int weeksWithBeBetter,
                                      BigDecimal volumeKg, List<Favorite> favorites) {

    public record Favorite(String exerciseId, String name, String gifUrl) {}
}
