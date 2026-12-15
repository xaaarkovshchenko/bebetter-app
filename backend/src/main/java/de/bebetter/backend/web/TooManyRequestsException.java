package de.bebetter.backend.web;

/** Zu viele Versuche in kurzer Zeit (HTTP 429). Retry-After in Sekunden. */
public class TooManyRequestsException extends ApiException {

    public static final String MESSAGE = "Too many attempts. Please try again in a few minutes.";

    private final long retryAfterSeconds;

    public TooManyRequestsException(long retryAfterSeconds) {
        super(MESSAGE);
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
