package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.media.ExerciseMedia;
import de.bebetter.backend.domain.ExerciseResult;
import de.bebetter.backend.domain.ExerciseSet;
import de.bebetter.backend.domain.ExerciseStanding;
import de.bebetter.backend.domain.PlanExercise;
import de.bebetter.backend.domain.TrainingPlan;
import de.bebetter.backend.domain.TrainingSession;
import de.bebetter.backend.dto.AlternativeResponse;
import de.bebetter.backend.dto.MarkResponse;
import de.bebetter.backend.dto.PlanResponse;
import de.bebetter.backend.dto.ResultDto;
import de.bebetter.backend.repository.ExerciseResultRepository;
import de.bebetter.backend.repository.PlanExerciseRepository;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.repository.TrainingPlanRepository;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.rules.CalorieEstimate;
import de.bebetter.backend.rules.RepScheme;
import de.bebetter.backend.web.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlanService {

    private final TrainingPlanRepository plans;
    private final PlanExerciseRepository planExercises;
    private final ProfileRepository profiles;
    private final UserRepository users;
    private final ExerciseResultRepository results;
    private final ResultService resultService;
    private final ExerciseCatalog catalog;
    private final PlanGenerator generator;
    private final UserTime userTime;
    private final ExerciseMedia media;
    private final FavoriteService favorites;

    public PlanService(TrainingPlanRepository plans, PlanExerciseRepository planExercises,
                       ProfileRepository profiles, UserRepository users,
                       ExerciseResultRepository results, ResultService resultService,
                       ExerciseCatalog catalog, PlanGenerator generator, UserTime userTime,
                       ExerciseMedia media, FavoriteService favorites) {
        this.plans = plans;
        this.planExercises = planExercises;
        this.profiles = profiles;
        this.users = users;
        this.results = results;
        this.resultService = resultService;
        this.catalog = catalog;
        this.generator = generator;
        this.userTime = userTime;
        this.media = media;
        this.favorites = favorites;
    }

    /**
     * Einheit ist vom eigenen Tag bis Sonntag ihrer (nicht abgeschlossenen) Woche bearbeitbar.
     * Simulierende Nutzer dürfen alle Einheiten der aktuellen Woche bearbeiten.
     */
    public static boolean isEditable(TrainingPlan plan, TrainingSession session, LocalDate today,
                                     boolean simulating) {
        return !plan.isEvaluated() && plan.contains(today)
                && (simulating || !today.isBefore(session.getDate()));
    }

    public static boolean isEditable(TrainingPlan plan, TrainingSession session, LocalDate today) {
        return isEditable(plan, session, today, false);
    }

    @Transactional(readOnly = true)
    public PlanResponse current(Long userId) {
        LocalDate today = userTime.today(userId);
        boolean simulating = userTime.simulating(userId);
        var plan = plans.findByUserIdAndWeekStart(userId, PlanGenerator.mondayOf(today))
                .orElseThrow(() -> new ApiException("No plan found."));
        List<Long> ids = new ArrayList<>();
        plan.getSessions().forEach(s -> s.getExercises().forEach(e -> ids.add(e.getId())));
        Map<Long, ExerciseResult> byPlanExercise = new HashMap<>();
        results.findByPlanExerciseIdIn(ids).forEach(r -> byPlanExercise.put(r.getPlanExerciseId(), r));
        Map<String, ExerciseStanding> standings = resultService.standings(userId);
        var favoriteRoots = favorites.roots(userId);
        BigDecimal bodyKg = profiles.findById(userId).map(p -> p.getWeightKg()).orElse(null);
        Map<String, List<ExerciseResult>> history = new HashMap<>();
        var exerciseIds = plan.getSessions().stream().flatMap(s -> s.getExercises().stream())
                .map(PlanExercise::getExerciseId).distinct().toList();
        if (!exerciseIds.isEmpty()) {
            results.findByUserIdAndExerciseIdInOrderByTrainingDateAscIdAsc(userId, exerciseIds)
                    .forEach(r -> history.computeIfAbsent(r.getExerciseId(), k -> new ArrayList<>()).add(r));
        }

        boolean allKnown = true;
        List<PlanResponse.Session> sessions = new ArrayList<>();
        for (TrainingSession s : plan.getSessions()) {
            boolean editable = isEditable(plan, s, today, simulating);
            List<PlanResponse.Exercise> exercises = new ArrayList<>();
            for (PlanExercise e : s.getExercises()) {
                var entry = catalog.find(e.getExerciseId());
                if (entry.isEmpty()) allKnown = false;
                exercises.add(exercise(e, entry, byPlanExercise.get(e.getId()),
                        standings.get(e.getExerciseId()), editable,
                        entry.isPresent() && favorites.isFavorite(favoriteRoots, e.getExerciseId()),
                        previous(history.get(e.getExerciseId()), e, s.getDate()), bodyKg));
            }
            sessions.add(new PlanResponse.Session(s.getId(), s.getLabel(), s.getDate(),
                    status(s), editable, s.isCarried(), exercises));
        }
        var user = users.findById(userId).orElseThrow(() -> new ApiException("Token is wrong."));
        return new PlanResponse(plan.getId(), plan.getWeekStart(), plan.getWeekEnd(),
                today, allKnown, sessions,
                new PlanResponse.Simulation(user.isCanSimulate(), user.getTimeOffsetDays()));
    }

    /** Alternativen derselben Muskelgruppe für eine Planübung. */
    @Transactional(readOnly = true)
    public List<AlternativeResponse> alternatives(Long userId, Long planExerciseId) {
        var e = ownSwappable(userId, planExerciseId, false);
        var profile = profiles.findById(userId)
                .orElseThrow(() -> new ApiException("Profile not found."));
        var standings = resultService.standings(userId);
        var inSession = e.getSession().getExercises().stream()
                .map(x -> catalog.find(x.getExerciseId()).map(catalog::root)
                        .map(CatalogEntry::id).orElse(x.getExerciseId()))
                .toList();
        List<AlternativeResponse> list = new ArrayList<>();
        var favoriteRoots = favorites.roots(userId);
        for (CatalogEntry root : generator.candidates(e.getBodyPart(), profile)) {
            if (inSession.contains(root.id())) continue;
            var planned = generator.plan(root, profile, standings, e.getSession().getDate());
            var best = standings.get(planned.entry().id());
            list.add(AlternativeResponse.of(planned, best == null ? null : best.getBest(),
                    media.gifUrl(planned.entry().id()), favoriteRoots.contains(root.id())));
        }
        // Lieblingsübungen zuerst, sonst Reihenfolge des Katalogs beibehalten (stabile Sortierung)
        list.sort(java.util.Comparator.comparing(a -> !a.favorite()));
        return list;
    }

    /** Übung gegen eine Alternative derselben Muskelgruppe tauschen (nur ohne Eintrag). */
    @Transactional
    public void swap(Long userId, Long planExerciseId, String exerciseId) {
        var profile = profiles.findForPlan(userId)   // Profilsperre wie beim Speichern
                .orElseThrow(() -> new ApiException("Profile not found."));
        var e = ownSwappable(userId, planExerciseId, true);
        var target = catalog.find(exerciseId)
                .orElseThrow(() -> new ApiException("Exercise not found."));
        var root = catalog.root(target);
        boolean allowed = generator.candidates(e.getBodyPart(), profile).stream()
                .anyMatch(c -> c.id().equals(root.id()));
        if (!allowed) throw new ApiException("Exercise is not a valid alternative.");
        var planned = generator.plan(root, profile, resultService.standings(userId),
                e.getSession().getDate());
        e.replace(planned.entry().id(), planned.weight(), planned.repTarget());
        planExercises.flush();
    }

    /** Höchstzahl der Übungen einer Einheit (Plan + eigene Übungen). */
    public static final int MAX_EXERCISES_PER_SESSION = 10;

    /** Eigene Übung zu einer Einheit der laufenden Woche hinzufügen (Plus-Knopf). */
    @Transactional
    public void addExercise(Long userId, Long sessionId, String exerciseId) {
        var profile = profiles.findForPlan(userId)   // Profilsperre wie beim Speichern
                .orElseThrow(() -> new ApiException("Profile not found."));
        if (sessionId == null || exerciseId == null) throw new ApiException("Exercise not found.");
        var plan = plans.findByUserIdAndWeekStart(userId, PlanGenerator.mondayOf(userTime.today(userId)))
                .filter(p -> !p.isEvaluated())
                .orElseThrow(() -> new ApiException("Session is not editable."));
        var session = plan.getSessions().stream().filter(x -> Objects.equals(x.getId(), sessionId))
                .findFirst().orElseThrow(() -> new ApiException("Session not found."));
        var target = catalog.find(exerciseId).orElseThrow(() -> new ApiException("Exercise not found."));
        var root = catalog.root(target);
        boolean allowed;
        try {
            allowed = generator.candidates(root.muscleGroup(), profile).stream()
                    .anyMatch(c -> c.id().equals(root.id()));
        } catch (ApiException ex) {
            allowed = false;
        }
        if (!allowed) throw new ApiException("Exercise does not fit your profile.");
        boolean already = session.getExercises().stream().anyMatch(x ->
                catalog.find(x.getExerciseId()).map(c -> catalog.root(c).id().equals(root.id())).orElse(false));
        if (already) throw new ApiException("Exercise is already in this training.");
        if (session.getExercises().size() >= MAX_EXERCISES_PER_SESSION)
            throw new ApiException("This training already has the maximum number of exercises.");
        var planned = generator.plan(root, profile, resultService.standings(userId), session.getDate());
        var scheme = RepScheme.of(profile.getGoal());
        int position = session.getExercises().stream().mapToInt(PlanExercise::getPosition).max().orElse(0) + 1;
        var added = new PlanExercise(position, planned.entry().id(), root.muscleGroup(),
                scheme.sets(), scheme.range(), planned.weight(), planned.repTarget());
        added.markExtra();
        session.addExercise(added);
        planExercises.flush();
    }

    /** Selbst hinzugefügte Übung wieder entfernen (nur ohne Eintrag). */
    @Transactional
    public void removeExercise(Long userId, Long planExerciseId) {
        profiles.findForPlan(userId).orElseThrow(() -> new ApiException("Profile not found."));
        var e = ownSwappable(userId, planExerciseId, true);
        if (!e.isExtra()) throw new ApiException("Only added exercises can be removed.");
        e.getSession().getExercises().remove(e);
        planExercises.flush();
    }

    private PlanExercise ownSwappable(Long userId, Long planExerciseId, boolean forWrite) {
        if (planExerciseId == null) throw new ApiException("Exercise not found.");
        var e = planExercises.findById(planExerciseId)
                .filter(x -> Objects.equals(x.getSession().getPlan().getUserId(), userId))
                .orElseThrow(() -> new ApiException("Exercise not found."));
        var plan = e.getSession().getPlan();
        LocalDate today = userTime.today(userId);
        if (plan.isEvaluated() || !plan.contains(today))
            throw new ApiException("Session is not editable.");
        if (forWrite && (e.getMark() != null || results.findByPlanExerciseId(e.getId()).isPresent()))
            throw new ApiException("Exercise already has a result.");
        return e;
    }

    // Reine Anzeige – ändert die Abschlussregel nicht
    private String status(TrainingSession s) {
        long marked = s.markedCount();
        if (marked == 0) return "OPEN";
        if (marked < s.getExercises().size()) return "IN_PROGRESS";
        long done = s.getExercises().stream().filter(e -> e.getMark().isDone()).count();
        if (done == marked) return "DONE";
        return done == 0 ? "FAILED" : "PARTIAL";
    }

    private PlanResponse.Exercise exercise(PlanExercise e, Optional<CatalogEntry> entry,
                                           ExerciseResult result, ExerciseStanding standing,
                                           boolean editable, boolean favorite,
                                           ExerciseResult previous, BigDecimal bodyKg) {
        var x = entry.orElse(null);
        boolean swappable = editable && x != null && e.getMark() == null && result == null;
        return new PlanResponse.Exercise(e.getId(), e.getExerciseId(),
                x == null ? null : x.name(), e.getBodyPart(),
                x == null ? null : x.muscleGroup(),
                x == null ? null : x.equipment().name().toLowerCase(),
                x == null ? null : media.gifUrl(x.id()), e.getSets(), e.getReps(), e.getRepTarget(),
                e.getWeightKg(), e.isBodyweight(),
                x == null ? (e.isBodyweight() ? "BODYWEIGHT" : "TOTAL") : x.loadType().name(),
                MarkResponse.of(e.getMark(), result), ResultDto.withSets(result),
                standing == null ? null : ResultDto.of(standing.getLast()),
                standing == null ? null : ResultDto.of(standing.getBest()),
                swappable, favorite, x == null ? List.of() : media.instructions(x.id()),
                ResultDto.withSets(previous),
                result == null ? null : CalorieEstimate.kcalFor(x == null ? e.getBodyPart() : x.muscleGroup(),
                        e.getSets(), result.getReps(), result.getSets().size(),
                        result.getSets().stream().mapToInt(ExerciseSet::getReps).sum(), bodyKg),
                e.isExtra());
    }

    /** Letztes Ergebnis derselben Übung aus einem anderen Training, nicht nach diesem Trainingstag. */
    static ExerciseResult previous(List<ExerciseResult> all, PlanExercise e, LocalDate sessionDate) {
        if (all == null) return null;
        ExerciseResult found = null;
        for (ExerciseResult r : all) {
            if (Objects.equals(r.getPlanExerciseId(), e.getId())) continue;
            if (r.getTrainingDate() != null && r.getTrainingDate().isAfter(sessionDate)) continue;
            found = r;
        }
        return found;
    }
}
