package de.bebetter.nutrition.domain;

/**
 * Foto zu einem Gericht: Bild-Adresse im Dienst, Fotograf, Link zur Quelle und Lizenz (Openverse,
 * Creative Commons). Ältere Bilder von Pixabay haben keine Lizenzangabe (license und licenseUrl null).
 */
public record MealImage(String url, String photographer, String sourceUrl, String license, String licenseUrl) {
}
