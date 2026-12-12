package de.bebetter.nutrition.domain;

/** Beispielfoto zu einem Gericht von Pixabay: Bild-Adresse im Dienst, Fotograf und Link zur Quelle. */
public record MealImage(String url, String photographer, String sourceUrl) {
}
