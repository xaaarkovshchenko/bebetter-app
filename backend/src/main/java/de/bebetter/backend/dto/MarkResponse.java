package de.bebetter.backend.dto;

import de.bebetter.backend.domain.ExerciseMark;
import de.bebetter.backend.domain.ExerciseResult;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Markierung einer Planübung; weight/reps/allSetsTopRange stammen aus dem eingetragenen Ergebnis. */
public record MarkResponse(Long id, LocalDate date, boolean done,
                           BigDecimal weight, int reps, boolean automatic,
                           boolean allSetsTopRange) {

    public static MarkResponse of(ExerciseMark m) {
        return of(m, null);
    }

    public static MarkResponse of(ExerciseMark m, ExerciseResult r) {
        if (m == null) return null;
        return new MarkResponse(m.getId(), m.getDate(), m.isDone(),
                r == null ? null : r.getWeightKg(), r == null ? 0 : r.getReps(),
                m.isAutomatic(), r != null && r.isAllSetsTop());
    }
}
