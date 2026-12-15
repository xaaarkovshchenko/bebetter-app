package de.bebetter.backend.dto;

/** Nach dem Passwortwechsel: alle alten Tokens sind ungültig, dieses Gerät bekommt ein neues. */
public record PasswordChangedResponse(String message, String token, long expiresIn) {
}
