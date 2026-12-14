package de.bebetter.backend.dto;

import java.time.LocalDate;

/**
 * Konto und Einstellungen für die Profilseite.
 * avatarPreset: Name eines gezeichneten Avatars oder null; avatarImage: eigenes Bild als data-URL oder null.
 */
public record AccountResponse(String name, String email, LocalDate memberSince, String units,
                              String avatarPreset, String avatarImage) {
}
