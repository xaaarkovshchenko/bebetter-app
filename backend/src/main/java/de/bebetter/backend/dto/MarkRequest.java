package de.bebetter.backend.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Eintrag nach einer Übung.
 * weight/reps = tatsächliches Ergebnis dieses Trainings (weight nur bei Übungen mit Gewicht).
 * sets = optional jeder Satz einzeln (1 bis 20); dann bestimmt der Server den besten Satz selbst
 * (Gewicht × (1 + Wdh ÷ 30)) und weight/reps werden ignoriert. Ohne sets gilt weight/reps als
 * bester Satz, einzeln gespeicherte Sätze werden dann entfernt.
 * Mit reps oder sets berechnet der Server „Ziel erreicht“ selbst (reps ≥ Wiederholungsziel); done
 * und allSetsTopRange werden dann ignoriert (nur noch für ältere Clients vorhanden).
 * Ohne reps wird nur „geschafft / nicht geschafft“ (done) gespeichert, ein vorhandenes Ergebnis bleibt.
 */
public record MarkRequest(Long sessionId, Long planExerciseId, Boolean done,
                          BigDecimal weight, Integer reps, Boolean allSetsTopRange,
                          List<SetInput> sets) {

    /** Ein Satz: Gewicht (bei Körpergewicht leer) und Wiederholungen. */
    public record SetInput(BigDecimal weight, Integer reps) {}

    public MarkRequest(Long sessionId, Long planExerciseId, Boolean done,
                       BigDecimal weight, Integer reps, Boolean allSetsTopRange) {
        this(sessionId, planExerciseId, done, weight, reps, allSetsTopRange, null);
    }

    /** Kompatibel zu älteren Clients, die nur done senden. */
    public MarkRequest(Long sessionId, Long planExerciseId, Boolean done) {
        this(sessionId, planExerciseId, done, null, null, null, null);
    }

    public boolean hasSets() {
        return sets != null && !sets.isEmpty();
    }
}
