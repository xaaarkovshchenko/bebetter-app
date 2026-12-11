package de.bebetter.backend.catalog;

import de.bebetter.backend.domain.EquipmentAccess;

/** Gerätetyp einer Katalogübung. */
public enum Equipment {
    BARBELL, DUMBBELL, MACHINE, CABLE, KETTLEBELL, BODYWEIGHT;

    /** Ist dieses Gerät mit der Ausstattung des Nutzers verfügbar? */
    public boolean availableWith(EquipmentAccess access) {
        return switch (access) {
            case GYM -> true;
            case HOME -> this == DUMBBELL || this == BODYWEIGHT;
            case BODYWEIGHT -> this == BODYWEIGHT;
        };
    }
}
