package de.bebetter.nutrition.ai;

// Auf dem Foto ist kein Essen zu sehen (oder die Anfrage gehört nicht zu Ernährung/Fitness)
public class NotFoodException extends RuntimeException {

    public NotFoodException() {
        super("No food recognized");
    }
}
