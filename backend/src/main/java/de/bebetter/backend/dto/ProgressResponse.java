package de.bebetter.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Verlauf für die Startseite (nur gelesen, aus gespeicherten Plänen und Ergebnissen).
 * weeks: je Woche geplante Einheiten und Trainingstage mit mindestens einem Ergebnis, älteste zuerst.
 * trainedDates: Tage in diesen Wochen mit mindestens einem Ergebnis. muscleSets: gleiche Zählung wie die
 * Muskelgruppen-Karte auf der Startseite (eingetragene von geplanten Sätzen, ohne automatische Einträge),
 * über die letzten 4 Wochen. streak: Wochen in Folge, über die ganze Zeit seit der ersten Planwoche, in denen alle geplanten Einheiten trainiert wurden (laufende Woche zählt erst,
 * wenn sie voll ist). strength: bis zu drei Übungen mit dem besten Satz je Woche nach
 * Gewicht × (1 + Wdh ÷ 30); Wochen ohne Ergebnis fehlen.
 */
public record ProgressResponse(LocalDate today, List<Week> weeks, int streak, List<Strength> strength,
                               List<LocalDate> trainedDates, List<MuscleSets> muscleSets) {

    public record Week(LocalDate weekStart, int planned, int trained) {}

    public record Strength(String exerciseId, String name, List<Point> points) {}

    /** Sätze je Muskelbereich (chest, back, legs, shoulders, arms, core) der letzten 4 Wochen: eingetragen von geplant. */
    public record MuscleSets(String category, int done, int planned) {}

    public record Point(LocalDate weekStart, BigDecimal value) {}
}
