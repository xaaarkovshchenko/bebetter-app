package de.bebetter.backend.dto;

import de.bebetter.backend.domain.EquipmentAccess;
import de.bebetter.backend.domain.FitnessLevel;
import de.bebetter.backend.domain.Gender;
import de.bebetter.backend.domain.Goal;
import de.bebetter.backend.domain.Weekday;
import java.math.BigDecimal;
import java.util.List;

public record ProfileRequest(Personal personal, Training training) {

    public record Personal(Integer age, Gender gender, Integer height, BigDecimal weight) {}

    /** equipment ist optional (ältere Clients): ohne Angabe gilt Fitnessstudio. */
    public record Training(Goal goal, FitnessLevel fitnessLevel, List<Weekday> trainingDays,
                           EquipmentAccess equipment) {

        public Training(Goal goal, FitnessLevel fitnessLevel, List<Weekday> trainingDays) {
            this(goal, fitnessLevel, trainingDays, null);
        }

        public EquipmentAccess equipmentOrDefault() {
            return equipment == null ? EquipmentAccess.GYM : equipment;
        }
    }
}