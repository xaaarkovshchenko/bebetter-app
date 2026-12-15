package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.catalog.LoadType;
import de.bebetter.backend.domain.ExerciseResult;
import de.bebetter.backend.domain.ExerciseStanding;
import de.bebetter.backend.domain.PlanExercise;
import de.bebetter.backend.repository.ExerciseResultRepository;
import de.bebetter.backend.repository.ExerciseStandingRepository;
import de.bebetter.backend.rules.Performance;
import de.bebetter.backend.rules.Progression;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Speichert Ergebnisse und hält je Nutzer und Übung das letzte und das beste Ergebnis aktuell.
 * Beide Verweise werden immer aus dem vollständigen Verlauf neu bestimmt; dadurch bleiben sie
 * auch bei Korrekturen, doppeltem Speichern oder gelöschten Wochen zuverlässig richtig.
 * Aufrufer halten die Profilsperre des Nutzers (gleichzeitige Anfragen laufen nacheinander).
 */
@Service
public class ResultService {

    private final ExerciseResultRepository results;
    private final ExerciseStandingRepository standings;
    private final ExerciseCatalog catalog;
    private final TimeProvider time;

    public ResultService(ExerciseResultRepository results, ExerciseStandingRepository standings,
                         ExerciseCatalog catalog, TimeProvider time) {
        this.results = results;
        this.standings = standings;
        this.catalog = catalog;
        this.time = time;
    }

    /** Legt das Ergebnis einer Planübung an oder ersetzt es (gleiche Zeile, keine Dubletten). */
    @Transactional(propagation = Propagation.MANDATORY)
    public ExerciseResult save(Long userId, PlanExercise exercise, LocalDate trainingDate,
                               BigDecimal weight, int reps, boolean targetMet,
                               boolean allSetsTop) {
        return save(userId, exercise, trainingDate, weight, reps, targetMet, allSetsTop, List.of());
    }

    /**
     * Wie oben, zusätzlich mit allen Sätzen einzeln (leer = nur der beste Satz; vorher einzeln
     * gespeicherte Sätze werden dann entfernt, damit Verlauf und Ergebnis zusammenpassen).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public ExerciseResult save(Long userId, PlanExercise exercise, LocalDate trainingDate,
                               BigDecimal weight, int reps, boolean targetMet,
                               boolean allSetsTop, List<ExerciseResult.SetValue> sets) {
        var now = time.now();
        var result = results.findByPlanExerciseId(exercise.getId())
                .orElseGet(() -> new ExerciseResult(userId, exercise.getExerciseId(),
                        exercise.getId(), now));
        result.update(trainingDate, weight, reps, targetMet, allSetsTop, now);
        if (!result.getSets().isEmpty()) {
            // Alte Sätze zuerst löschen, dann neue anlegen (Satznummer ist je Ergebnis eindeutig)
            result.replaceSets(List.of());
            result = results.saveAndFlush(result);
        }
        result.replaceSets(sets);
        result = results.saveAndFlush(result);
        recompute(userId, exercise.getExerciseId());
        return result;
    }

    /** Ergebnis einer Planübung entfernen (z. B. beim Tausch vor dem Eintrag nicht nötig). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void delete(Long userId, PlanExercise exercise) {
        results.findByPlanExerciseId(exercise.getId()).ifPresent(r -> {
            standings.findByUserIdAndExerciseId(userId, r.getExerciseId())
                    .ifPresent(standings::delete);
            standings.flush();
            results.delete(r);
            results.flush();
            recompute(userId, r.getExerciseId());
        });
    }

    /** Letztes und bestes Ergebnis aus dem Verlauf neu bestimmen. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recompute(Long userId, String exerciseId) {
        List<ExerciseResult> history =
                results.findByUserIdAndExerciseIdOrderByTrainingDateAscIdAsc(userId, exerciseId);
        var existing = standings.findByUserIdAndExerciseId(userId, exerciseId);
        if (history.isEmpty()) {
            existing.ifPresent(standings::delete);
            standings.flush();
            return;
        }
        LoadType type = catalog.find(exerciseId).map(CatalogEntry::loadType)
                .orElse(history.get(0).getWeightKg() == null ? LoadType.BODYWEIGHT : LoadType.TOTAL);
        ExerciseResult best = null;
        for (ExerciseResult r : history) {
            if (best == null || Performance.better(type, view(r), view(best))) best = r;
        }
        var standing = existing.orElseGet(() -> new ExerciseStanding(userId, exerciseId));
        standing.setLast(history.get(history.size() - 1));
        standing.setBest(best);
        standings.saveAndFlush(standing);
    }

    /** Nach gelöschten Wochen (Simulation zurücksetzen) alle Stände neu aufbauen. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recomputeAll(Long userId) {
        for (String id : results.findExerciseIds(userId)) recompute(userId, id);
        // Stände ohne Verlauf entfernen
        for (ExerciseStanding s : standings.findByUserId(userId)) {
            if (results.findByUserIdAndExerciseIdOrderByTrainingDateAscIdAsc(userId,
                    s.getExerciseId()).isEmpty()) standings.delete(s);
        }
        standings.flush();
    }

    @Transactional(readOnly = true)
    public Map<String, ExerciseStanding> standings(Long userId) {
        Map<String, ExerciseStanding> map = new HashMap<>();
        standings.findByUserId(userId).forEach(s -> map.put(s.getExerciseId(), s));
        return map;
    }

    public static Progression.Last last(ExerciseStanding s) {
        if (s == null) return null;
        var r = s.getLast();
        return new Progression.Last(r.getWeightKg(), r.getReps(), r.getTrainingDate());
    }

    private static Performance.Result view(ExerciseResult r) {
        return new Performance.Result(r.getWeightKg(), r.getReps());
    }
}
