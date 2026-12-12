package de.bebetter.nutrition.domain;

import java.util.List;

// Eine Mahlzeit im Plan (id ist null, solange sie nicht gespeichert ist; image optional)
public record Meal(Long id, MealSlot slot, String name, List<Ingredient> ingredients,
                   String preparation, Macros macros, MealImage image) {

    public Meal(Long id, MealSlot slot, String name, List<Ingredient> ingredients, String preparation, Macros macros) {
        this(id, slot, name, ingredients, preparation, macros, null);
    }

    public Meal withImage(MealImage newImage) {
        return new Meal(id, slot, name, ingredients, preparation, macros, newImage);
    }
}
