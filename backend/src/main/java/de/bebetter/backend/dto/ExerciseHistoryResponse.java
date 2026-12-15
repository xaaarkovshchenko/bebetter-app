package de.bebetter.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Verlauf einer Übung für das Statistik-Fenster (nur gelesen).
 * points: je eingetragenem Training der Satz, value = Gewicht × (1 + Wdh ÷ 30) bei Übungen mit Gewicht,
 * sonst die Wiederholungen; kcal = MET-Schätzung (null ohne Körpergewicht im Profil).
 * loggedSets = einzeln eingetragene Sätze (leer, wenn nur der beste Satz eingetragen wurde); dann ist
 * sets die Zahl der eingetragenen Sätze statt der geplanten.
 * best = persönliche Bestleistung (aller Zeiten), trainings = Anzahl aller Einträge.
 */
public record ExerciseHistoryResponse(String exerciseId, String name, String muscleGroup, String loadType,
                                      ResultDto best, int trainings, List<Point> points) {

    public record Point(LocalDate date, BigDecimal weight, int reps, int sets, BigDecimal value,
                        boolean targetMet, Integer kcal, List<ResultDto.SetDto> loggedSets) {}
}
