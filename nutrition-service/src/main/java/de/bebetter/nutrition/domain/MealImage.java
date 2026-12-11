package de.bebetter.nutrition.domain;

/** Beispielfoto zu einem Gericht aus Pexels: Bild, Fotograf und Link zur Quelle (Pflicht-Nennung). */
public record MealImage(String url, String photographer, String sourceUrl) {
}
