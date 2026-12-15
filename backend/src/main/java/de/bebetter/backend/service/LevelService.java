package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.domain.FitnessLevel;
import de.bebetter.backend.domain.Profile;
import de.bebetter.backend.dto.LevelSuggestionResponse;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.repository.TrainingPlanRepository;
import de.bebetter.backend.rules.LevelCheck;
import de.bebetter.backend.web.ApiException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Vorschlag, von Anfänger auf Fortgeschritten zu wechseln ({@link LevelCheck}). */
@Service
public class LevelService {

    /** Nach „Später“ erscheint der Vorschlag frühestens nach so vielen Wochen wieder. */
    static final int PAUSE_WEEKS = 4;

    private final ProfileRepository profiles;
    private final TrainingPlanRepository plans;
    private final ExerciseCatalog catalog;
    private final JdbcTemplate jdbc;
    private final UserTime userTime;
    private final TimeProvider time;

    public LevelService(ProfileRepository profiles, TrainingPlanRepository plans,
                        ExerciseCatalog catalog, JdbcTemplate jdbc, UserTime userTime,
                        TimeProvider time) {
        this.profiles = profiles;
        this.plans = plans;
        this.catalog = catalog;
        this.jdbc = jdbc;
        this.userTime = userTime;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public LevelSuggestionResponse suggestion(Long userId) {
        Profile profile = profile(userId);
        LocalDate today = userTime.today(userId);
        var outcome = LevelCheck.check(entries(userId), today);
        boolean beginner = profile.getFitnessLevel() == FitnessLevel.BEGINNER;
        LocalDate dismissed = profile.getLevelHintDismissed();
        boolean paused = dismissed != null && today.isBefore(dismissed.plusWeeks(PAUSE_WEEKS));
        return new LevelSuggestionResponse(beginner && outcome.suggest() && !paused,
                profile.getFitnessLevel().code(), outcome.weeks(), outcome.trainings(),
                outcome.checked(), outcome.progressed(), LevelCheck.MIN_WEEKS,
                LevelCheck.MIN_TRAININGS, LevelCheck.WINDOW_WEEKS, nextMonday(today));
    }

    /** Vorschlag annehmen: ab nächstem Montag Fortgeschritten (wie eine Profiländerung). */
    @Transactional
    public LevelSuggestionResponse accept(Long userId) {
        Profile profile = profile(userId);
        if (profile.getFitnessLevel() != FitnessLevel.ADVANCED) {
            profile.setFitnessLevel(FitnessLevel.ADVANCED);
            profile.setUpdatedAt(time.now());
            if (plans.existsByUserId(userId)) {
                profile.setReplanFrom(nextMonday(userTime.today(userId)));
            }
            profiles.saveAndFlush(profile);
        }
        return suggestion(userId);
    }

    /** „Später“: Vorschlag für {@value #PAUSE_WEEKS} Wochen ausblenden. */
    @Transactional
    public LevelSuggestionResponse dismiss(Long userId) {
        Profile profile = profile(userId);
        profile.setLevelHintDismissed(userTime.today(userId));
        profiles.saveAndFlush(profile);
        return suggestion(userId);
    }

    private Profile profile(Long userId) {
        return profiles.findById(userId).orElseThrow(() -> new ApiException("Profile not found."));
    }

    private static LocalDate nextMonday(LocalDate today) {
        return PlanGenerator.mondayOf(today).plusWeeks(1);
    }

    private List<LevelCheck.Entry> entries(Long userId) {
        List<LevelCheck.Entry> list = new ArrayList<>();
        jdbc.query("""
                select uebung_id, trainingsdatum, gewicht_kg, wiederholungen
                from trainingsergebnis where nutzer_id = ?
                order by trainingsdatum, id""", rs -> {
            var entry = catalog.find(rs.getString(1));
            if (entry.isEmpty()) return;
            CatalogEntry e = entry.get();
            List<String> chain = catalog.chain(e).stream().map(CatalogEntry::id).toList();
            list.add(new LevelCheck.Entry(chain.get(0), Math.max(0, chain.indexOf(e.id())),
                    e.loadType(), rs.getDate(2).toLocalDate(), rs.getBigDecimal(3), rs.getInt(4)));
        }, userId);
        return list;
    }
}
