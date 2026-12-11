package de.bebetter.nutrition.domain;

import java.time.LocalDate;

// Ein Eintrag im Ernährungstagebuch
public record LogEntry(long id, LocalDate date, EntrySource source, String description, Macros macros,
                       String confidence) {
}
