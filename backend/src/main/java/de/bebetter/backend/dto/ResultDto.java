package de.bebetter.backend.dto;

import de.bebetter.backend.domain.ExerciseResult;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Tatsächlich erbrachte Leistung (Gewicht und Wiederholungen aus demselben Satz). */
public record ResultDto(BigDecimal weight, int reps, boolean targetMet, boolean allSetsTopRange,
                        LocalDate date) {

    public static ResultDto of(ExerciseResult r) {
        return r == null ? null : new ResultDto(r.getWeightKg(), r.getReps(), r.isTargetMet(),
                r.isAllSetsTop(), r.getTrainingDate());
    }
}
