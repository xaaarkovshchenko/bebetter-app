package de.bebetter.nutrition.ai;

// Der KI-Anbieter ist nicht erreichbar, überlastet, am Limit oder hat ungültig geantwortet
public class AiUnavailableException extends RuntimeException {

    public enum Reason { RATE_LIMITED, OVERLOADED, OTHER }

    private final Reason reason;

    public AiUnavailableException(String message, Reason reason) {
        super(message);
        this.reason = reason;
    }

    public AiUnavailableException(String message, boolean rateLimited) {
        this(message, rateLimited ? Reason.RATE_LIMITED : Reason.OTHER);
    }

    public Reason reason() {
        return reason;
    }

    public boolean rateLimited() {
        return reason == Reason.RATE_LIMITED;
    }
}
