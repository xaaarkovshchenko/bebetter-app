package de.bebetter.nutrition.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.List;

// Eine Mahlzeit im Plan (id ist null, solange sie nicht gespeichert ist; image optional).
// searchName: englischer Gerichtname für die Fotosuche, wird nicht gespeichert und nicht ausgeliefert.
public record Meal(Long id, MealSlot slot, String name, List<Ingredient> ingredients,
                   String preparation, Macros macros, MealImage image, @JsonIgnore String searchName) {

    public Meal(Long id, MealSlot slot, String name, List<Ingredient> ingredients, String preparation, Macros macros,
                MealImage image) {
        this(id, slot, name, ingredients, preparation, macros, image, null);
    }

    public Meal(Long id, MealSlot slot, String name, List<Ingredient> ingredients, String preparation, Macros macros) {
        this(id, slot, name, ingredients, preparation, macros, null, null);
    }

    public Meal withImage(MealImage newImage) {
        return new Meal(id, slot, name, ingredients, preparation, macros, newImage, searchName);
    }

    /** Begriff für die Fotosuche: englischer Name, sonst der Name. */
    @JsonIgnore
    public String imageQuery() {
        return searchName == null || searchName.isBlank() ? name : searchName;
    }
}
