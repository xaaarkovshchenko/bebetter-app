package de.bebetter.backend.dto;

import java.math.BigDecimal;

/**
 * Eintrag nach einer Übung.
 * done = angezeigte Vorgabe geschafft. weight/reps = bestes tatsächliches Satzergebnis dieses
 * Trainings (beide aus demselben Satz; weight nur bei Übungen mit Gewicht). allSetsTopRange =
 * obere Wiederholungsgrenze in allen vorgegebenen Sätzen mit diesem Gewicht sauber erreicht.
 * Ohne reps wird nur „geschafft / nicht geschafft“ gespeichert, ein vorhandenes Ergebnis bleibt.
 */
public record MarkRequest(Long sessionId, Long planExerciseId, Boolean done,
                          BigDecimal weight, Integer reps, Boolean allSetsTopRange) {

    /** Kompatibel zu älteren Clients, die nur done senden. */
    public MarkRequest(Long sessionId, Long planExerciseId, Boolean done) {
        this(sessionId, planExerciseId, done, null, null, null);
    }
}
