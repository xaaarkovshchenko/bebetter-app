package de.bebetter.backend.dto;

import java.math.BigDecimal;

/**
 * Eintrag nach einer Übung.
 * weight/reps = tatsächliches Ergebnis dieses Trainings (weight nur bei Übungen mit Gewicht).
 * Mit reps berechnet der Server „Ziel erreicht“ selbst (reps ≥ Wiederholungsziel); done und
 * allSetsTopRange werden dann ignoriert (nur noch für ältere Clients vorhanden).
 * Ohne reps wird nur „geschafft / nicht geschafft“ (done) gespeichert, ein vorhandenes Ergebnis bleibt.
 */
public record MarkRequest(Long sessionId, Long planExerciseId, Boolean done,
                          BigDecimal weight, Integer reps, Boolean allSetsTopRange) {

    /** Kompatibel zu älteren Clients, die nur done senden. */
    public MarkRequest(Long sessionId, Long planExerciseId, Boolean done) {
        this(sessionId, planExerciseId, done, null, null, null);
    }
}
