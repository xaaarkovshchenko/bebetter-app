package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.catalog.LoadType;
import de.bebetter.backend.domain.ExerciseMark;
import de.bebetter.backend.domain.ExerciseResult;
import de.bebetter.backend.dto.MarkRequest;
import de.bebetter.backend.dto.MarkResponse;
import de.bebetter.backend.rules.RepScheme;
import de.bebetter.backend.repository.ExerciseResultRepository;
import de.bebetter.backend.repository.PlanExerciseRepository;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.web.ApiException;
import de.bebetter.backend.web.InvalidInputException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Eintrag nach einer Übung: geschafft / nicht geschafft plus bestes Satzergebnis.
 * Erneutes Senden derselben Eingabe ändert dieselben Zeilen (keine Dubletten, keine
 * zusätzliche Steigerung – Vorschläge entstehen erst beim nächsten Wochenplan).
 */
@Service
public class MarkService {

    public static final int REPS_MIN = 1;
    public static final int REPS_MAX = 200;
    public static final BigDecimal WEIGHT_MAX = new BigDecimal("500");

    private final ProfileRepository profiles;
    private final PlanExerciseRepository exercises;
    private final ExerciseResultRepository results;
    private final ResultService resultService;
    private final ExerciseCatalog catalog;
    private final TimeProvider time;
    private final UserTime userTime;

    public MarkService(ProfileRepository profiles, PlanExerciseRepository exercises,
                       ExerciseResultRepository results, ResultService resultService,
                       ExerciseCatalog catalog, TimeProvider time, UserTime userTime) {
        this.profiles = profiles;
        this.exercises = exercises;
        this.results = results;
        this.resultService = resultService;
        this.catalog = catalog;
        this.time = time;
        this.userTime = userTime;
    }

    @Transactional
    public MarkResponse save(Long userId, MarkRequest r) {
        if (r == null || r.sessionId() == null || r.sessionId() < 1
                || r.planExerciseId() == null || r.planExerciseId() < 1
                || (r.done() == null && r.reps() == null))
            throw new ApiException("Invalid training values.");

        // Dieselbe Profilsperre wie Planerstellung/Wochenwechsel: parallele Anfragen warten
        var profile = profiles.findForPlan(userId)
                .orElseThrow(() -> new ApiException("Profile not found."));

        // Fremde oder nicht passende Übung -> dieselbe Meldung wie unbekannte
        var exercise = exercises.findOwn(r.planExerciseId(), r.sessionId(), userId)
                .orElseThrow(() -> new ApiException("Exercise not found."));
        var session = exercise.getSession();
        var plan = session.getPlan();
        var today = userTime.today(userId);
        if (!PlanService.isEditable(plan, session, today, userTime.simulating(userId)))
            throw new ApiException("Session is not editable.");

        LoadType type = catalog.find(exercise.getExerciseId()).map(CatalogEntry::loadType)
                .orElse(exercise.isBodyweight() ? LoadType.BODYWEIGHT : LoadType.TOTAL);
        BigDecimal weight = validate(r, type);

        // Mit Wiederholungen gilt die Übung als erledigt; „Ziel erreicht“ leitet die App selbst ab
        // (keine Häkchen mehr): Wiederholungen ≥ Wiederholungsziel dieses Trainings.
        RepScheme scheme = RepScheme.of(profile.getGoal());
        int target = exercise.getRepTarget() != null ? exercise.getRepTarget() : scheme.target();
        boolean done = r.reps() != null || r.done();
        boolean targetMet = r.reps() != null && r.reps() >= target;
        boolean jump = r.reps() != null && r.reps() >= scheme.jump();

        if (exercise.getMark() == null) {
            exercise.setMark(new ExerciseMark(today, done, null, 0, false, time.now()));
        } else {
            exercise.getMark().update(today, done, null, 0); // gleiche ID
        }
        exercises.flush();

        ExerciseResult result;
        if (r.reps() != null) {
            result = resultService.save(userId, exercise, session.getDate(), weight, r.reps(),
                    targetMet, jump);
        } else {
            result = results.findByPlanExerciseId(exercise.getId()).orElse(null);
        }
        return MarkResponse.of(exercise.getMark(), result);
    }

    /** Prüft Gewicht und Wiederholungen; Werte außerhalb des Vorgabebereichs sind erlaubt. */
    private BigDecimal validate(MarkRequest r, LoadType type) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (r.reps() == null) {
            if (r.weight() != null) errors.put("reps", "Please enter the repetitions of this set.");
        } else if (r.reps() < REPS_MIN || r.reps() > REPS_MAX) {
            errors.put("reps", "Allowed are 1 to 200 repetitions.");
        }
        BigDecimal weight = null;
        if (r.reps() != null && type != LoadType.BODYWEIGHT) {
            if (r.weight() == null) {
                errors.put("weight", "Please enter the weight of this set.");
            } else if (r.weight().signum() < 0 || r.weight().compareTo(WEIGHT_MAX) > 0) {
                errors.put("weight", "Allowed are 0 to 500 kg.");
            } else if (r.weight().stripTrailingZeros().scale() > 2) {
                errors.put("weight", "Please use at most two decimal places.");
            } else {
                weight = r.weight().setScale(2, RoundingMode.UNNECESSARY);
            }
        }
        if (!errors.isEmpty()) throw new InvalidInputException(errors);
        return weight;
    }
}
