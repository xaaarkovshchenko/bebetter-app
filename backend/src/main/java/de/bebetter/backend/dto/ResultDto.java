package de.bebetter.backend.dto;

import de.bebetter.backend.domain.ExerciseResult;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Tatsächlich erbrachte Leistung: weight/reps = bester Satz (Gewicht und Wiederholungen aus
 * demselben Satz). sets = alle einzeln eingetragenen Sätze; leer, wenn nur der beste Satz
 * eingetragen wurde; null, wo die Sätze nicht mitgeladen werden (Rekorde, Katalog, Alternativen).
 */
public record ResultDto(BigDecimal weight, int reps, boolean targetMet, boolean allSetsTopRange,
                        LocalDate date, List<SetDto> sets) {

    /** Ein einzeln eingetragener Satz. */
    public record SetDto(int number, BigDecimal weight, int reps) {}

    /** Ohne Sätze (für Übersichten). */
    public static ResultDto of(ExerciseResult r) {
        return r == null ? null : new ResultDto(r.getWeightKg(), r.getReps(), r.isTargetMet(),
                r.isAllSetsTop(), r.getTrainingDate(), null);
    }

    /** Mit allen einzeln eingetragenen Sätzen (innerhalb einer Transaktion aufrufen). */
    public static ResultDto withSets(ExerciseResult r) {
        return r == null ? null : new ResultDto(r.getWeightKg(), r.getReps(), r.isTargetMet(),
                r.isAllSetsTop(), r.getTrainingDate(), r.getSets().stream()
                        .map(s -> new SetDto(s.getNumber(), s.getWeightKg(), s.getReps())).toList());
    }
}
