package de.bebetter.backend.service;

import de.bebetter.backend.dto.PlanResponse;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.repository.TrainingPlanRepository;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Wochensimulation für vom Admin freigeschaltete Nutzer: die fachliche Zeit dieses Nutzers
 * springt um eine Woche nach vorn, der reguläre Wochenwechsel läuft sofort. So lässt sich die
 * Progression über mehrere Wochen an einem Tag testen. Zurücksetzen löscht die simulierten
 * Zukunftswochen samt Ergebnissen und baut letzte/beste Ergebnisse neu auf.
 */
@Service
public class SimulationService {

    public static final int MAX_OFFSET_DAYS = 3650;

    private final UserRepository users;
    private final ProfileRepository profiles;
    private final TrainingPlanRepository plans;
    private final WeekChangeService weekChange;
    private final ResultService results;
    private final TimeProvider time;

    public SimulationService(UserRepository users, ProfileRepository profiles,
                             TrainingPlanRepository plans, WeekChangeService weekChange,
                             ResultService results, TimeProvider time) {
        this.users = users;
        this.profiles = profiles;
        this.plans = plans;
        this.weekChange = weekChange;
        this.results = results;
        this.time = time;
    }

    @Transactional
    public PlanResponse.Simulation nextWeek(Long userId) {
        var user = users.findForDelete(userId)
                .orElseThrow(() -> new ApiException("Token is wrong."));
        if (!user.isCanSimulate()) throw new ApiException("Simulation is not enabled.");
        if (!plans.existsByUserId(userId)) throw new ApiException("No plan found.");
        if (user.getTimeOffsetDays() + 7 > MAX_OFFSET_DAYS)
            throw new ApiException("Simulation limit reached.");
        user.setTimeOffsetDays(user.getTimeOffsetDays() + 7);
        users.saveAndFlush(user);
        weekChange.update(userId);
        return new PlanResponse.Simulation(true, user.getTimeOffsetDays());
    }

    @Transactional
    public PlanResponse.Simulation reset(Long userId) {
        var user = users.findForDelete(userId)
                .orElseThrow(() -> new ApiException("Token is wrong."));
        resetInternal(userId);
        return new PlanResponse.Simulation(user.isCanSimulate(), 0);
    }

    /** Auch vom Admin genutzt, wenn die Freigabe entzogen wird. */
    @Transactional
    public void resetInternal(Long userId) {
        var user = users.findById(userId).orElseThrow(() -> new ApiException("User not found."));
        profiles.findForPlan(userId);   // Profilsperre
        var realMonday = PlanGenerator.mondayOf(time.today());
        plans.findAll().stream()
                .filter(p -> p.getUserId().equals(userId) && p.getWeekStart().isAfter(realMonday))
                .forEach(plans::delete);
        plans.flush();
        // Aktuelle echte Woche wieder bearbeitbar machen, falls sie durch die Simulation abgeschlossen wurde
        plans.findByUserIdAndWeekStart(userId, realMonday).ifPresent(p -> p.setEvaluated(false));
        user.setTimeOffsetDays(0);
        users.saveAndFlush(user);
        results.recomputeAll(userId);
    }
}
