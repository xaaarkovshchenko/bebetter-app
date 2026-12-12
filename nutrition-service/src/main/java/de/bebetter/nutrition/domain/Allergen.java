package de.bebetter.nutrition.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Unverträglichkeiten (als Chips auswählbar)
public enum Allergen {
    LACTOSE("lactose"),
    GLUTEN("gluten"),
    TREE_NUTS("tree_nuts"),
    PEANUTS("peanuts"),
    EGG("egg"),
    SOY("soy"),
    FISH("fish"),
    SHELLFISH("shellfish");

    private final String code;

    Allergen(String code) {
        this.code = code;
    }

    @JsonValue
    public String code() {
        return code;
    }

    @JsonCreator
    public static Allergen fromCode(String code) {
        for (Allergen value : values()) {
            if (value.code.equalsIgnoreCase(code)) return value;
        }
        throw new IllegalArgumentException("Unknown value: " + code);
    }
}
