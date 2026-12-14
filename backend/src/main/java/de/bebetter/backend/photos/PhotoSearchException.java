package de.bebetter.backend.photos;

import org.springframework.http.HttpStatus;

/** Fehler der Bildersuche mit passendem HTTP-Status (503 kein Key / Pexels weg, 429 Limit). */
public class PhotoSearchException extends RuntimeException {

    private final HttpStatus status;

    public PhotoSearchException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
