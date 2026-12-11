package de.bebetter.nutrition.ai;

import de.bebetter.nutrition.domain.MealSlot;

// Kein Gericht passt zu Ernährungsform, Unverträglichkeiten und Abneigungen
public class NoMealFitsException extends RuntimeException {

    private final MealSlot slot;

    public NoMealFitsException(MealSlot slot) {
        super("No meal fits for " + slot.code());
        this.slot = slot;
    }

    public MealSlot slot() {
        return slot;
    }
}
