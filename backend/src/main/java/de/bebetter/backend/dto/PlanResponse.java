package de.bebetter.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PlanResponse(Long planId, LocalDate weekStart, LocalDate weekEnd,
                           LocalDate today, boolean exerciseDataAvailable,
                           List<Session> sessions, Simulation simulation) {

    // status: OPEN | IN_PROGRESS | DONE | FAILED | PARTIAL
    // available: serverseitig bearbeitbar beim Laden; carried: Einheit wurde in der Vorwoche nicht trainiert
    public record Session(Long sessionId, String label, LocalDate date,
                          String status, boolean available, boolean carried,
                          List<Exercise> exercises) {}

    /**
     * Vorgabe einer Übung.
     * reps = Wiederholungsbereich (z. B. "8-12"), repTarget = konkretes Ziel in diesem Training,
     * weight = vorgeschlagenes Gewicht (Bedeutung siehe loadType: TOTAL, PER_HAND, ASSISTED;
     * null bei BODYWEIGHT). result = Eintrag dieses Trainings, last/best = Stand der Übung.
     * previous = letztes Ergebnis derselben Übung vor diesem Training („Letztes Mal“).
     * kcal = geschätzter Verbrauch dieses Trainings (MET-Schätzung, nur mit Ergebnis und Körpergewicht).
     * extra = vom Nutzer hinzugefügt (kann entfernt werden, solange kein Ergebnis eingetragen ist).
     */
    public record Exercise(Long planExerciseId, String exerciseId, String name, String bodyPart,
                           String targetMuscle, String equipment, String imageUrl,
                           int sets, String reps, Integer repTarget, BigDecimal weight,
                           boolean bodyweight, String loadType, MarkResponse mark,
                           ResultDto result, ResultDto last, ResultDto best,
                           boolean swappable, boolean favorite,
                           java.util.List<String> instructions,
                           ResultDto previous, Integer kcal, boolean extra) {}

    /** allowed = vom Admin freigeschaltet; offsetDays = simulierte Tage in der Zukunft. */
    public record Simulation(boolean allowed, int offsetDays) {}
}
