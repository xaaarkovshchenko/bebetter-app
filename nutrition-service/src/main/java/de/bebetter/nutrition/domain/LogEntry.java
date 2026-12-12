package de.bebetter.nutrition.domain;

import java.time.LocalDate;

// Ein Eintrag im Ernährungstagebuch. image: Vorschaubild als data:-URL (Foto) oder Adresse des Beispielfotos
// (Meal ideas), sonst null
public record LogEntry(long id, LocalDate date, EntrySource source, String description, Macros macros,
                       String confidence, String image) {
}
