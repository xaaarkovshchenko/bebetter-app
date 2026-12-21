package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.domain.FitnessLevel;
import de.bebetter.backend.domain.PlanExercise;
import de.bebetter.backend.domain.Profile;
import de.bebetter.backend.domain.TrainingSession;
import de.bebetter.backend.dto.CatalogItem;
import de.bebetter.backend.dto.ResultDto;
import de.bebetter.backend.media.ExerciseMedia;
import de.bebetter.backend.repository.ExerciseResultRepository;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.repository.TrainingPlanRepository;
import de.bebetter.backend.rules.Progression;
import de.bebetter.backend.web.ApiException;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Übungskatalog mit persönlichen Angaben und Tausch ins heutige Training. */
@Service
public class CatalogService {

    private final ExerciseCatalog catalog;
    private final ExerciseMedia media;
    private final FavoriteService favorites;
    private final ResultService resultService;
    private final ProfileRepository profiles;
    private final TrainingPlanRepository plans;
    private final ExerciseResultRepository results;
    private final PlanGenerator generator;
    private final PlanService planService;
    private final UserTime userTime;

    public CatalogService(ExerciseCatalog catalog, ExerciseMedia media, FavoriteService favorites,
                          ResultService resultService, ProfileRepository profiles,
                          TrainingPlanRepository plans, ExerciseResultRepository results,
                          PlanGenerator generator, PlanService planService, UserTime userTime) {
        this.catalog = catalog;
        this.media = media;
        this.favorites = favorites;
        this.resultService = resultService;
        this.profiles = profiles;
        this.plans = plans;
        this.results = results;
        this.generator = generator;
        this.planService = planService;
        this.userTime = userTime;
    }

    @Transactional(readOnly = true)
    public List<CatalogItem> list(Long userId) {
        var profile = profiles.findById(userId).orElse(null);
        var standings = resultService.standings(userId);
        var favoriteRoots = favorites.roots(userId);
        var today = userTime.today(userId);
        var session = todaySession(userId);
        var withResult = withResult(session);
        return catalog.visible().stream()
                .sorted(Comparator.comparing(CatalogEntry::muscleGroup).thenComparing(CatalogEntry::name))
                .map(e -> {
                    var root = catalog.root(e);
                    boolean fits = profile != null && fits(e, profile);
                    Progression.Suggestion s = fits
                            ? Progression.next(e, profile.getGoal(),
                                ResultService.last(standings.get(e.id())), today,
                                PlanGenerator.person(profile))
                            : null;
                    var standing = standings.get(e.id());
                    boolean inToday = session.map(x -> x.getExercises().stream()
                            .anyMatch(p -> sameRoot(p.getExerciseId(), root))).orElse(false);
                    var slot = inToday || profile == null ? null
                            : session.flatMap(x -> slot(x, root, profile, withResult)).map(p ->
                                new CatalogItem.TodaySlot(p.getId(), p.getExerciseId(),
                                        catalog.find(p.getExerciseId()).map(CatalogEntry::name).orElse(null)))
                              .orElse(null);
                    return new CatalogItem(e.id(), e.name(), e.muscleGroup(),
                            e.equipment().name().toLowerCase(), e.loadType().name(), e.advancedOnly(),
                            e.goals().stream().map(g -> g.code()).sorted().toList(),
                            media.gifUrl(e.id()), media.instructions(e.id()),
                            favoriteRoots.contains(root.id()), fits,
                            s == null ? null : s.weight(), s == null ? null : s.repTarget(),
                            standing == null ? null : ResultDto.of(standing.getBest()),
                            standing == null ? null : ResultDto.of(standing.getLast()),
                            slot, inToday, profile != null && locked(e, profile));
                })
                .toList();
    }

    /** Übung ins heutige Training übernehmen: ersetzt die passende Übung derselben Muskelgruppe. */
    @Transactional
    public CatalogItem.TodaySlot useToday(Long userId, String exerciseId) {
        var entry = catalog.find(exerciseId).orElseThrow(() -> new ApiException("Exercise not found."));
        var profile = profiles.findById(userId).orElseThrow(() -> new ApiException("Profile not found."));
        var root = catalog.root(entry);
        var session = todaySession(userId)
                .orElseThrow(() -> new ApiException("There is no training today."));
        if (session.getExercises().stream().anyMatch(p -> sameRoot(p.getExerciseId(), root)))
            throw new ApiException("Exercise is already in today's training.");
        var target = slot(session, root, profile, withResult(Optional.of(session))).orElseThrow(() ->
                new ApiException("Today's training has no open exercise of this muscle group."));
        var replaced = new CatalogItem.TodaySlot(target.getId(), target.getExerciseId(),
                catalog.find(target.getExerciseId()).map(CatalogEntry::name).orElse(null));
        planService.swap(userId, target.getId(), root.id());
        return replaced;
    }

    private boolean fits(CatalogEntry e, Profile p) {
        return e.equipment().availableWith(p.getEquipment())
                && (!e.advancedOnly() || p.getFitnessLevel() == FitnessLevel.ADVANCED);
    }

    /** Nur das Level fehlt: Fortgeschrittenen-Übung, Ausstattung vorhanden. */
    private boolean locked(CatalogEntry e, Profile p) {
        return e.advancedOnly() && p.getFitnessLevel() != FitnessLevel.ADVANCED
                && e.equipment().availableWith(p.getEquipment());
    }

    private boolean sameRoot(String planExerciseId, CatalogEntry root) {
        return catalog.find(planExerciseId).map(x -> catalog.root(x).id().equals(root.id())).orElse(false);
    }

    /** Heutige, noch bearbeitbare Einheit des Nutzers. */
    private Optional<TrainingSession> todaySession(Long userId) {
        var today = userTime.today(userId);
        boolean simulating = userTime.simulating(userId);
        return plans.findByUserIdAndWeekStart(userId, PlanGenerator.mondayOf(today))
                .flatMap(plan -> plan.getSessions().stream()
                        .filter(s -> s.getDate().equals(today))
                        .filter(s -> PlanService.isEditable(plan, s, today, simulating))
                        .findFirst());
    }

    /** Erste Übung derselben Muskelgruppe ohne Eintrag, sofern die neue Übung als Alternative erlaubt ist. */
    private java.util.Set<Long> withResult(Optional<TrainingSession> session) {
        var ids = session.map(s -> s.getExercises().stream().map(PlanExercise::getId).toList())
                .orElse(List.of());
        var set = new java.util.HashSet<Long>();
        if (!ids.isEmpty()) results.findByPlanExerciseIdIn(ids).forEach(r -> set.add(r.getPlanExerciseId()));
        return set;
    }

    private Optional<PlanExercise> slot(TrainingSession session, CatalogEntry root, Profile profile,
                                        java.util.Set<Long> withResult) {
        boolean allowed;
        try {
            allowed = generator.candidates(root.muscleGroup(), profile).stream()
                    .anyMatch(c -> c.id().equals(root.id()));
        } catch (ApiException ex) {
            allowed = false;
        }
        if (!allowed) return Optional.empty();
        return session.getExercises().stream()
                .filter(p -> root.muscleGroup().equals(p.getBodyPart()))
                .filter(p -> p.getMark() == null && !withResult.contains(p.getId()))
                .findFirst();
    }
}
