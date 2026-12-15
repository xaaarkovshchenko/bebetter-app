package de.bebetter.backend.controller;

import de.bebetter.backend.domain.TrainingPlan;
import de.bebetter.backend.dto.AddExerciseRequest;
import de.bebetter.backend.dto.AlternativeResponse;
import de.bebetter.backend.dto.MessageResponse;
import de.bebetter.backend.dto.PlanCreatedResponse;
import de.bebetter.backend.dto.PlanResponse;
import de.bebetter.backend.dto.CalorieDay;
import de.bebetter.backend.dto.ExerciseHistoryResponse;
import de.bebetter.backend.dto.ProgressResponse;
import de.bebetter.backend.dto.RecordResponse;
import de.bebetter.backend.dto.SwapRequest;
import de.bebetter.backend.service.PlanGenerator;
import de.bebetter.backend.dto.CatalogItem;
import de.bebetter.backend.service.CatalogService;
import de.bebetter.backend.service.FavoriteService;
import de.bebetter.backend.service.PlanService;
import de.bebetter.backend.service.RecordService;
import de.bebetter.backend.service.WeekChangeService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PlanController {

    private final PlanGenerator generator;
    private final PlanService plans;
    private final WeekChangeService weekChange;
    private final RecordService records;
    private final FavoriteService favorites;
    private final CatalogService catalog;

    public PlanController(PlanGenerator generator, PlanService plans,
                          WeekChangeService weekChange, RecordService records,
                          FavoriteService favorites, CatalogService catalog) {
        this.favorites = favorites;
        this.catalog = catalog;
        this.generator = generator;
        this.plans = plans;
        this.weekChange = weekChange;
        this.records = records;
    }

    @PostMapping("/plans")
    public PlanCreatedResponse create(@AuthenticationPrincipal Jwt jwt) {
        Long userId = Long.valueOf(jwt.getSubject());
        weekChange.update(userId);   // verpasste Wochen zuerst nachholen
        TrainingPlan plan = generator.create(userId);
        return new PlanCreatedResponse("Plan created successfully.", plan.getId(),
                plan.getWeekStart());
    }

    @GetMapping("/plans/current")
    public PlanResponse current(@AuthenticationPrincipal Jwt jwt) {
        Long userId = Long.valueOf(jwt.getSubject());
        weekChange.update(userId);   // verpasste Wochen zuerst nachholen
        return plans.current(userId);
    }

    @GetMapping("/plans/exercises/{id}/alternatives")
    public List<AlternativeResponse> alternatives(@AuthenticationPrincipal Jwt jwt,
                                                  @PathVariable Long id) {
        return plans.alternatives(Long.valueOf(jwt.getSubject()), id);
    }

    @PostMapping("/plans/exercises/{id}/swap")
    public MessageResponse swap(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                @RequestBody SwapRequest request) {
        plans.swap(Long.valueOf(jwt.getSubject()), id,
                request == null ? null : request.exerciseId());
        return new MessageResponse("Exercise replaced.");
    }

    @PostMapping("/plans/sessions/{id}/exercises")
    public MessageResponse addExercise(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                       @RequestBody AddExerciseRequest request) {
        plans.addExercise(Long.valueOf(jwt.getSubject()), id,
                request == null ? null : request.exerciseId());
        return new MessageResponse("Exercise added.");
    }

    @DeleteMapping("/plans/exercises/{id}")
    public MessageResponse removeExercise(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        plans.removeExercise(Long.valueOf(jwt.getSubject()), id);
        return new MessageResponse("Exercise removed.");
    }

    @GetMapping("/records")
    public List<RecordResponse> records(@AuthenticationPrincipal Jwt jwt) {
        return records.list(Long.valueOf(jwt.getSubject()));
    }

    /** Verlauf für die Startseite: Trainings je Woche, Serie, Kraftverlauf (nur lesen). */
    @GetMapping("/records/progress")
    public ProgressResponse progress(@AuthenticationPrincipal Jwt jwt,
                                     @RequestParam(defaultValue = "12") int weeks) {
        return records.progress(Long.valueOf(jwt.getSubject()), weeks);
    }

    /** Kennzahlen seit der Registrierung für die Profilseite (nur lesen). */
    @GetMapping("/records/summary")
    public de.bebetter.backend.dto.TrainingSummaryResponse summary(@AuthenticationPrincipal Jwt jwt) {
        return records.summary(Long.valueOf(jwt.getSubject()));
    }

    /** Verlauf einer Übung für das Statistik-Fenster (nur lesen). */
    @GetMapping("/records/history/{exerciseId}")
    public ExerciseHistoryResponse history(@AuthenticationPrincipal Jwt jwt, @PathVariable String exerciseId,
                                           @RequestParam(defaultValue = "12") int weeks) {
        return records.history(Long.valueOf(jwt.getSubject()), exerciseId, weeks);
    }

    /** Geschätzter Trainingsverbrauch je Tag (MET-Schätzung, nur lesen). */
    @GetMapping("/records/calories")
    public List<CalorieDay> calories(@AuthenticationPrincipal Jwt jwt,
                                     @RequestParam(defaultValue = "7") int days) {
        return records.calories(Long.valueOf(jwt.getSubject()), days);
    }

    /** Lieblingsübungen (IDs der Grundübungen). */
    @GetMapping("/favorites")
    public List<String> favorites(@AuthenticationPrincipal Jwt jwt) {
        return favorites.list(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping("/favorites/{exerciseId}")
    public MessageResponse addFavorite(@AuthenticationPrincipal Jwt jwt, @PathVariable String exerciseId) {
        favorites.add(Long.valueOf(jwt.getSubject()), exerciseId);
        return new MessageResponse("Favorite saved.");
    }

    @DeleteMapping("/favorites/{exerciseId}")
    public MessageResponse removeFavorite(@AuthenticationPrincipal Jwt jwt, @PathVariable String exerciseId) {
        favorites.remove(Long.valueOf(jwt.getSubject()), exerciseId);
        return new MessageResponse("Favorite removed.");
    }

    /** Übungskatalog mit persönlichen Angaben. */
    @GetMapping("/catalog")
    public List<CatalogItem> catalog(@AuthenticationPrincipal Jwt jwt) {
        return catalog.list(Long.valueOf(jwt.getSubject()));
    }

    /** Übung ins heutige Training übernehmen (ersetzt eine offene Übung derselben Muskelgruppe). */
    @PostMapping("/catalog/{exerciseId}/use-today")
    public MessageResponse useToday(@AuthenticationPrincipal Jwt jwt, @PathVariable String exerciseId) {
        var replaced = catalog.useToday(Long.valueOf(jwt.getSubject()), exerciseId);
        return new MessageResponse("Added to today's training"
                + (replaced.name() == null ? "." : " instead of " + replaced.name() + "."));
    }
}
