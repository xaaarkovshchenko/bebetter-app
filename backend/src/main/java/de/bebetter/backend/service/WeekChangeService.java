package de.bebetter.backend.service;

import de.bebetter.backend.domain.ExerciseMark;
import de.bebetter.backend.domain.PlanExercise;
import de.bebetter.backend.domain.TrainingPlan;
import de.bebetter.backend.domain.TrainingSession;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.repository.TrainingPlanRepository;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Wochenwechsel: alte Woche abschließen, dann den nächsten Plan neu erstellen.
 * Die Vorschläge der neuen Woche kommen aus den eingetragenen Ergebnissen (Progression);
 * verpasste Trainings zählen nicht als Leistung 0.
 */
@Service
public class WeekChangeService {

    private final ProfileRepository profiles;
    private final TrainingPlanRepository plans;
    private final TimeProvider time;
    private final UserTime userTime;
    private final PlanGenerator generator;

    public WeekChangeService(ProfileRepository profiles, TrainingPlanRepository plans,
                             TimeProvider time, UserTime userTime, PlanGenerator generator) {
        this.profiles = profiles;
        this.plans = plans;
        this.time = time;
        this.userTime = userTime;
        this.generator = generator;
    }

    @Transactional
    public void update(Long userId) {
        var profile = profiles.findForPlan(userId).orElse(null);   // Profilsperre
        if (profile == null) return;

        TrainingPlan last = plans.findFirstByUserIdOrderByWeekStartDesc(userId).orElse(null);
        var monday = PlanGenerator.mondayOf(userTime.today(userId));

        while (last != null && last.getWeekStart().isBefore(monday)) {
            // 1) Abschluss: offene Übungen teilweise markierter Einheiten automatisch "nicht geschafft"
            Set<Integer> untouched = new HashSet<>();
            for (TrainingSession s : last.getSessions()) {
                if (s.markedCount() == 0) {
                    untouched.add(s.getPosition());
                    continue;
                }
                for (PlanExercise e : s.getExercises()) {
                    if (e.getMark() == null) {
                        e.setMark(new ExerciseMark(last.getWeekEnd(), false, null, 0, true,
                                time.now()));
                    }
                }
            }
            last.setEvaluated(true);

            // 2) Neuer Plan aus Katalog und Ergebnissen (Profiländerungen wirken automatisch)
            var start = last.getWeekStart().plusWeeks(1);
            TrainingPlan next = generator.build(profile, start);
            // Hinweis für die Anzeige: Einheit wurde in der Vorwoche gar nicht trainiert
            next.getSessions().forEach(s -> s.setCarried(untouched.contains(s.getPosition())));
            if (profile.getReplanFrom() != null && !start.isBefore(profile.getReplanFrom())) {
                profile.setReplanFrom(null);
            }
            last = plans.saveAndFlush(next);
        }
    }
}
