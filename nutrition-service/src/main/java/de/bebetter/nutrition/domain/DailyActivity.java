package de.bebetter.nutrition.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Bewegung im Alltag ohne Training: sitzend, viel stehend/gehend, körperlich
public enum DailyActivity {
    SEDENTARY("sedentary"),
    MODERATE("moderate"),
    ACTIVE("active");

    private final String code;

    DailyActivity(String code) {
        this.code = code;
    }

    @JsonValue
    public String code() {
        return code;
    }

    @JsonCreator
    public static DailyActivity fromCode(String code) {
        for (DailyActivity value : values()) {
            if (value.code.equalsIgnoreCase(code)) return value;
        }
        throw new IllegalArgumentException("Unknown value: " + code);
    }
}
