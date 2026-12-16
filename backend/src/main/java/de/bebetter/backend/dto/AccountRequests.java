package de.bebetter.backend.dto;

/** Eingaben der Settings-Seite. */
public final class AccountRequests {

    private AccountRequests() {
    }

    /** Name und E-Mail; das aktuelle Passwort ist nur für eine neue E-Mail nötig. */
    public record Details(String name, String email, String currentPassword) {}

    public record Password(String currentPassword, String newPassword) {}

    /** Bestätigung mit dem Passwort (Konto löschen). */
    public record Confirm(String password) {}

    /** Nur gesetzte Felder werden geändert. */
    public record Settings(String design, String language) {}

    /** Entweder preset (gezeichneter Avatar) oder image (data-URL eines kleinen JPEG/PNG). */
    public record Avatar(String preset, String image) {}

    /** Zustimmungen nachholen (ältere Konten oder neue Fassung der Texte), wie bei der Registrierung. */
    public record Consents(Boolean acceptTerms, Boolean healthConsent) {}
}
