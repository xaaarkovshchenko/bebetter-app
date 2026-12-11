package de.bebetter.backend.dto;

/**
 * Persönliche Bestleistung und letztes Ergebnis einer Übung.
 * trainings = wie oft ein Ergebnis für diese Übung eingetragen wurde.
 */
public record RecordResponse(String exerciseId, String name, String muscleGroup,
                             String loadType, ResultDto best, ResultDto heaviest, ResultDto last,
                             String imageUrl, int trainings) {}
