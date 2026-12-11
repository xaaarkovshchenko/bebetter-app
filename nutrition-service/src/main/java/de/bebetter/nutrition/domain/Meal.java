package de.bebetter.nutrition.domain;

import java.util.List;

// Eine Mahlzeit im Plan (id ist null, solange sie nicht gespeichert ist)
public record Meal(Long id, MealSlot slot, String name, List<Ingredient> ingredients,
                   String preparation, Macros macros) {
}
