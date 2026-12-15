package de.bebetter.backend.dto;
//KI-Log Nr. 11
/**
 * acceptTerms: Nutzungsbedingungen akzeptiert und Datenschutzerklärung gelesen.
 * healthConsent: ausdrückliche Einwilligung in die Verarbeitung von Körper- und Gesundheitsdaten (Art. 9 DSGVO).
 * Beide müssen true sein, sonst wird kein Konto angelegt.
 */
public record RegistrationRequest(String name, String email, String password,
                                  Boolean acceptTerms, Boolean healthConsent) {
}
