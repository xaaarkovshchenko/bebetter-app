package de.bebetter.backend.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** Welche Ausstattung dem Nutzer zur Verfügung steht. */
public enum EquipmentAccess {
    /** Fitnessstudio: alle Geräte. */
    GYM("gym"),
    /** Zuhause: Kurzhanteln und Körpergewicht. */
    HOME("home"),
    /** Nur Körpergewicht. */
    BODYWEIGHT("bodyweight");

    private final String code;

    EquipmentAccess(String code) {
        this.code = code;
    }

    @JsonValue
    public String code() {
        return code;
    }

    @JsonCreator
    public static EquipmentAccess fromCode(String code) {
        for (EquipmentAccess value : values()) {
            if (value.code.equalsIgnoreCase(code)) return value;
        }
        throw new IllegalArgumentException("Unknown equipment: " + code);
    }
}
