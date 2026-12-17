package de.bebetter.nutrition.web;

import de.bebetter.nutrition.domain.EntrySource;
import de.bebetter.nutrition.domain.LogEntry;
import de.bebetter.nutrition.domain.PhotoEstimate;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.Plan;
import de.bebetter.nutrition.domain.Preferences;
import de.bebetter.nutrition.domain.Targets;
import de.bebetter.nutrition.service.NutritionService;
import java.util.List;
import java.util.Map;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/nutrition")
public class NutritionController {

    /** source: manual (Standard) oder photo (geprüfte Fotoschätzung, dann mit confidence) */
    public record ManualEntry(String description, Integer kcal, Integer protein, Integer carbs, Integer fat,
                              String source, String confidence, String thumbnail, String slot) {
    }

    private final NutritionService service;
    private final de.bebetter.nutrition.service.MealImages images;

    public NutritionController(NutritionService service, de.bebetter.nutrition.service.MealImages images) {
        this.service = service;
        this.images = images;
    }

    private static long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Token is wrong.");
        }
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    /** Beispielfotos für Meal ideas (öffentlich, damit <img> sie ohne Token laden kann; keine Nutzerdaten) */
    @GetMapping("/images/{id}")
    public org.springframework.http.ResponseEntity<byte[]> image(@PathVariable long id) {
        return images.image(id)
                .map(img -> org.springframework.http.ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(img.mime()))
                        .cacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofDays(7)))
                        .body(img.data()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found."));
    }

    @GetMapping("/status")
    public NutritionService.Status status(@AuthenticationPrincipal Jwt jwt) {
        return service.status(userId(jwt));
    }

    @PostMapping("/consent")
    public NutritionService.Status consent(@AuthenticationPrincipal Jwt jwt) {
        return service.giveConsent(userId(jwt));
    }

    /** Zustimmung zum KI-Hinweis zurücknehmen (Profil → Settings). */
    @DeleteMapping("/consent")
    public NutritionService.Status withdrawConsent(@AuthenticationPrincipal Jwt jwt) {
        return service.withdrawConsent(userId(jwt));
    }

    /** Alle Ernährungsdaten des Nutzers für den Datenexport (nur lesen). */
    @GetMapping("/export")
    public Map<String, Object> export(@AuthenticationPrincipal Jwt jwt) {
        return service.export(userId(jwt));
    }

    /** Löscht alle Ernährungsdaten des Nutzers (Teil von „Konto löschen“). */
    @DeleteMapping("/account")
    public Map<String, String> deleteAccount(@AuthenticationPrincipal Jwt jwt) {
        service.deleteUser(userId(jwt));
        return Map.of("message", "Nutrition data deleted.");
    }

    @PutMapping("/preferences")
    public Preferences preferences(@AuthenticationPrincipal Jwt jwt, @RequestBody Preferences body) {
        return service.savePreferences(userId(jwt), body);
    }

    @GetMapping("/targets")
    public Targets targets(@AuthenticationPrincipal Jwt jwt) {
        return service.targets(userId(jwt), jwt.getTokenValue());
    }

    /** Heute oder (nur ansehen) ein früherer Tag: ?date=2026-12-16 */
    @GetMapping("/today")
    public NutritionService.Today today(@AuthenticationPrincipal Jwt jwt,
                                        @RequestParam(value = "date", required = false) String date) {
        java.time.LocalDate day = null;
        if (date != null && !date.isBlank()) {
            try {
                day = java.time.LocalDate.parse(date);
            } catch (java.time.format.DateTimeParseException e) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Please choose a valid day.");
            }
        }
        return service.overview(userId(jwt), jwt.getTokenValue(), day);
    }

    public record WaterBody(Integer glasses) {
    }

    /** Wasser heute: Anzahl Gläser setzen. */
    @PutMapping("/water")
    public Map<String, Integer> water(@AuthenticationPrincipal Jwt jwt, @RequestBody WaterBody body) {
        return Map.of("glasses", service.setWater(userId(jwt), body == null ? null : body.glasses()));
    }

    /** Zuletzt gegessen, zum schnellen Wiedereintragen. */
    @GetMapping("/recent")
    public List<LogEntry> recent(@AuthenticationPrincipal Jwt jwt) {
        return service.recent(userId(jwt));
    }

    /** Kalorien und Makros je Tag (Startseite), nur lesen. */
    @GetMapping("/history")
    public List<NutritionService.HistoryDay> history(@AuthenticationPrincipal Jwt jwt,
                                                     @RequestParam(defaultValue = "7") int days) {
        return service.history(userId(jwt), days);
    }

    @PostMapping("/plans")
    @ResponseStatus(HttpStatus.CREATED)
    public Plan createPlan(@AuthenticationPrincipal Jwt jwt) {
        return service.createPlan(userId(jwt), jwt.getTokenValue());
    }

    @PostMapping(value = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PhotoEstimate photo(@AuthenticationPrincipal Jwt jwt, @RequestPart("image") MultipartFile image,
                               @RequestParam(value = "grams", required = false) Integer grams) {
        byte[] bytes;
        try {
            bytes = image.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please choose a photo.");
        }
        return service.estimatePhoto(userId(jwt), bytes, image.getContentType(), grams);
    }

    @PostMapping("/plans/{planId}/meals/{mealId}/eaten")
    @ResponseStatus(HttpStatus.CREATED)
    public LogEntry eaten(@AuthenticationPrincipal Jwt jwt, @PathVariable long planId, @PathVariable long mealId) {
        return service.markEaten(userId(jwt), planId, mealId);
    }

    @PostMapping("/log")
    @ResponseStatus(HttpStatus.CREATED)
    public LogEntry addEntry(@AuthenticationPrincipal Jwt jwt, @RequestBody ManualEntry body) {
        Macros macros = body == null || body.kcal() == null ? null : new Macros(body.kcal(),
                orZero(body.protein()), orZero(body.carbs()), orZero(body.fat()));
        EntrySource source = body != null && "photo".equals(body.source()) ? EntrySource.PHOTO : EntrySource.MANUAL;
        return service.addEntry(userId(jwt), body == null ? null : body.description(), macros, source,
                body == null ? null : body.confidence(), body == null ? null : body.thumbnail(),
                body == null ? null : body.slot());
    }

    @DeleteMapping("/log/{entryId}")
    public Map<String, String> deleteEntry(@AuthenticationPrincipal Jwt jwt, @PathVariable long entryId) {
        service.deleteEntry(userId(jwt), entryId);
        return Map.of("message", "Entry deleted.");
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }
}
