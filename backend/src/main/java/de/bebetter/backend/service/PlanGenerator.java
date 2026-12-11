package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.domain.ExerciseStanding;
import de.bebetter.backend.domain.FitnessLevel;
import de.bebetter.backend.domain.PlanExercise;
import de.bebetter.backend.domain.Profile;
import de.bebetter.backend.domain.TrainingPlan;
import de.bebetter.backend.domain.TrainingSession;
import de.bebetter.backend.domain.Weekday;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.repository.TrainingPlanRepository;
import de.bebetter.backend.rules.Progression;
import de.bebetter.backend.rules.RepScheme;
import de.bebetter.backend.rules.StartWeight;
import de.bebetter.backend.rules.WeekTemplate;
import de.bebetter.backend.web.ApiException;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Erstellt Wochenpläne aus dem eigenen Katalog.
 * <ol>
 *   <li>Je Tag die Muskelgruppen aus {@link WeekTemplate}, Anzahl nach Trainingsniveau.</li>
 *   <li>Je Platz eine passende Übung (Ziel, Niveau, Ausstattung). Die Auswahl ist pro Nutzer,
 *       Woche und Platz fest (gleicher Seed → gleicher Plan) und vermeidet Wiederholungen
 *       innerhalb der Woche, solange genug Übungen da sind.</li>
 *   <li>Bei Körpergewichtsübungen die passende Variante aus dem bisherigen Verlauf.</li>
 *   <li>Vorschlag aus dem letzten Ergebnis ({@link Progression}) oder – ohne Ergebnis – der
 *       personalisierte Ausgangsvorschlag ({@link StartWeight}).</li>
 * </ol>
 */
@Service
public class PlanGenerator {

    private final ExerciseCatalog catalog;
    private final ProfileRepository profiles;
    private final TrainingPlanRepository plans;
    private final TimeProvider time;
    private final UserTime userTime;
    private final ResultService results;

    public PlanGenerator(ExerciseCatalog catalog, ProfileRepository profiles,
                         TrainingPlanRepository plans, TimeProvider time, UserTime userTime,
                         ResultService results) {
        this.catalog = catalog;
        this.profiles = profiles;
        this.plans = plans;
        this.time = time;
        this.userTime = userTime;
        this.results = results;
    }

    /** Vorschlag für eine konkrete Übung bzw. Variante. */
    public record Planned(CatalogEntry entry, BigDecimal weight, int repTarget) {}

    public static LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** Erster Plan eines Nutzers (POST /plans). */
    @Transactional
    public TrainingPlan create(Long userId) {
        Profile profile = profiles.findForPlan(userId)
                .orElseThrow(() -> new ApiException("Profile not found."));
        LocalDate monday = mondayOf(userTime.today(userId));

        var existing = plans.findByUserIdAndWeekStart(userId, monday);
        if (existing.isPresent()) return existing.get();   // idempotent
        if (plans.existsByUserId(userId))
            throw new ApiException("Plan week is not current.");

        TrainingPlan plan = build(profile, monday);
        profile.setReplanFrom(null);   // erster Plan nutzt bereits das aktuelle Profil
        return plans.saveAndFlush(plan);
    }

    /** Baut den Plan einer Woche (Erstplan und jeder Wochenwechsel). */
    public TrainingPlan build(Profile profile, LocalDate monday) {
        Long userId = profile.getUserId();
        Map<String, ExerciseStanding> standings = results.standings(userId);
        RepScheme scheme = RepScheme.of(profile.getGoal());
        int count = WeekTemplate.exercisesPerSession(profile.getFitnessLevel());

        TrainingPlan plan = new TrainingPlan(userId, monday, time.now());
        List<Weekday> days = profile.getTrainingDayList().stream().sorted().toList();
        Set<String> usedThisWeek = new HashSet<>();
        for (int day = 0; day < 3; day++) {
            LocalDate date = monday.plusDays(days.get(day).toDayOfWeek().getValue() - 1);
            var session = new TrainingSession(WeekTemplate.LABELS.get(day), day + 1, date);
            Set<String> usedToday = new HashSet<>();
            List<String> slots = WeekTemplate.slots(day, count);
            for (int slot = 0; slot < slots.size(); slot++) {
                String group = slots.get(slot);
                CatalogEntry root = pick(group, profile, monday, day, slot, usedThisWeek, usedToday);
                usedThisWeek.add(root.id());
                usedToday.add(root.id());
                Planned p = plan(root, profile, standings, date);
                session.addExercise(new PlanExercise(slot + 1, p.entry().id(), group,
                        scheme.sets(), scheme.range(), p.weight(), p.repTarget()));
            }
            plan.addSession(session);
        }
        return plan;
    }

    private CatalogEntry pick(String group, Profile profile, LocalDate monday, int day, int slot,
                              Set<String> usedThisWeek, Set<String> usedToday) {
        List<CatalogEntry> all = candidates(group, profile);
        List<CatalogEntry> fresh = all.stream()
                .filter(e -> !usedThisWeek.contains(e.id())).toList();
        List<CatalogEntry> pool = !fresh.isEmpty() ? fresh
                : all.stream().filter(e -> !usedToday.contains(e.id())).toList();
        if (pool.isEmpty()) pool = all;
        long seed = profile.getUserId() * 1_000_003L + monday.toEpochDay() * 101L
                + day * 17L + slot;
        return pool.get(new Random(seed).nextInt(pool.size()));
    }

    /** Passende Übungen einer Muskelgruppe für dieses Profil (je Variantenkette die Wurzel). */
    public List<CatalogEntry> candidates(String group, Profile profile) {
        var list = catalog.candidates(group, profile.getGoal(), profile.getFitnessLevel(),
                profile.getEquipment());
        if (list.isEmpty()) {
            list = catalog.candidatesAnyGoal(group, profile.getFitnessLevel(),
                    profile.getEquipment());
        }
        if (list.isEmpty()) throw new ApiException("No suitable exercises for " + group + ".");
        return list;
    }

    /** Variante bestimmen und Vorschlag berechnen. */
    public Planned plan(CatalogEntry root, Profile profile, Map<String, ExerciseStanding> standings,
                        LocalDate date) {
        List<CatalogEntry> chain = catalog.chain(root);
        CatalogEntry entry = chain.get(0);
        Progression.Last last = ResultService.last(standings.get(entry.id()));
        if (chain.size() > 1) {
            int highest = -1;
            for (int i = 0; i < chain.size(); i++) {
                if (standings.containsKey(chain.get(i).id())) highest = i;
            }
            if (highest < 0) {
                // Noch nie trainiert: Fortgeschrittene starten eine Stufe schwerer
                int start = profile.getFitnessLevel() == FitnessLevel.ADVANCED ? 1 : 0;
                entry = chain.get(start);
                last = null;
            } else {
                entry = chain.get(highest);
                last = ResultService.last(standings.get(entry.id()));
                switch (Progression.variantMove(entry, profile.getGoal(), last)) {
                    case HARDER -> entry = chain.get(highest + 1);
                    case EASIER -> entry = chain.get(highest - 1);
                    case STAY -> { }
                }
                last = ResultService.last(standings.get(entry.id()));
            }
        }
        var s = Progression.next(entry, profile.getGoal(), last, date, person(profile));
        return new Planned(entry, s.weight(), s.repTarget());
    }

    public static StartWeight.Person person(Profile p) {
        return new StartWeight.Person(p.getAge(), p.getGender(), p.getHeightCm(),
                p.getWeightKg(), p.getFitnessLevel(), p.getGoal());
    }
}
