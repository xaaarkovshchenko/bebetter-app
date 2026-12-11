package de.bebetter.backend.dto;

/** Persönliche Bestleistung und letztes Ergebnis einer Übung. */
public record RecordResponse(String exerciseId, String name, String muscleGroup,
                             String loadType, ResultDto best, ResultDto last) {}
