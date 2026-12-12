package de.bebetter.nutrition.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

// Herkunft eines Tagebucheintrags
public enum EntrySource {
    PLAN("plan"),
    MANUAL("manual"),
    PHOTO("photo");

    private final String code;

    EntrySource(String code) {
        this.code = code;
    }

    @JsonValue
    public String code() {
        return code;
    }

    @JsonCreator
    public static EntrySource fromCode(String code) {
        for (EntrySource value : values()) {
            if (value.code.equalsIgnoreCase(code)) return value;
        }
        throw new IllegalArgumentException("Unknown value: " + code);
    }
}
