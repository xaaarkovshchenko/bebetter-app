package de.bebetter.backend.dto;

import java.time.LocalDate;

/**
 * Konto und Einstellungen für die Profilseite.
* design: gewähltes Design der App.
 * language: gewählte Sprache (en, de, ru, uk) oder null, wenn noch keine gewählt ist.
 * avatarPreset: Name eines gezeichneten Avatars oder null; avatarImage: eigenes Bild als data-URL oder null.
 */
public record AccountResponse(String name, String email, LocalDate memberSince, String units,
                              String avatarPreset, String avatarImage, String design, String language) {
}
