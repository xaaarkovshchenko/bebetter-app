package de.bebetter.backend.dto;

import java.time.LocalDate;

/**
 * Vorschlag „Wechsel auf Fortgeschritten“ mit den Zahlen für die Erklärung.
 * show = Karte anzeigen; nextPlanFrom = Montag, ab dem ein angenommener Wechsel gilt.
 */
public record LevelSuggestionResponse(boolean show, String level, int weeks, int trainings,
                                      int checked, int progressed, int minWeeks,
                                      int minTrainings, int windowWeeks, LocalDate nextPlanFrom) {}
