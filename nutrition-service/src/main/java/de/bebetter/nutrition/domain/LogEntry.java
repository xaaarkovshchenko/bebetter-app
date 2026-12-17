package de.bebetter.nutrition.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;

// Ein Eintrag im Ernährungstagebuch. image: Vorschaubild als data:-URL (Foto) oder Adresse des Beispielfotos
// (Meal ideas), sonst null. slot: Mahlzeit (breakfast, lunch, snack, dinner); createdAt: Zeitpunkt des Eintrags
public record LogEntry(long id, LocalDate date, EntrySource source, String description, Macros macros,
                       String confidence, String image, MealSlot slot, OffsetDateTime createdAt) {
}
