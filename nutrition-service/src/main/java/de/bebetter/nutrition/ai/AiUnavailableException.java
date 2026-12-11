package de.bebetter.nutrition.ai;

// Der KI-Anbieter ist nicht erreichbar, überlastet oder hat ungültig geantwortet
public class AiUnavailableException extends RuntimeException {

    private final boolean rateLimited;

    public AiUnavailableException(String message, boolean rateLimited) {
        super(message);
        this.rateLimited = rateLimited;
    }

    public boolean rateLimited() {
        return rateLimited;
    }
}
