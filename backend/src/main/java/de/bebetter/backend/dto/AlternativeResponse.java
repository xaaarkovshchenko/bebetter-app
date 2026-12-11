package de.bebetter.backend.dto;

import de.bebetter.backend.domain.ExerciseResult;
import de.bebetter.backend.service.PlanGenerator;
import java.math.BigDecimal;

/** Mögliche Alternative mit dem Vorschlag, den sie im Plan bekäme. */
public record AlternativeResponse(String exerciseId, String name, String muscleGroup,
                                  String equipment, String loadType, BigDecimal weight,
                                  int repTarget, ResultDto best) {

    public static AlternativeResponse of(PlanGenerator.Planned p, ExerciseResult best) {
        var e = p.entry();
        return new AlternativeResponse(e.id(), e.name(), e.muscleGroup(),
                e.equipment().name().toLowerCase(), e.loadType().name(), p.weight(),
                p.repTarget(), ResultDto.of(best));
    }
}
