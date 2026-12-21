package de.bebetter.nutrition.service;

import de.bebetter.nutrition.ai.AiUnavailableException;
import de.bebetter.nutrition.ai.MealPlanRequest;
import de.bebetter.nutrition.ai.NotFoodException;
import de.bebetter.nutrition.ai.NoMealFitsException;
import de.bebetter.nutrition.ai.NutritionAi;
import de.bebetter.nutrition.config.NutritionProperties;
import de.bebetter.nutrition.domain.EntrySource;
import de.bebetter.nutrition.domain.LogEntry;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.MealSlot;
import de.bebetter.nutrition.domain.PhotoEstimate;
import de.bebetter.nutrition.domain.Plan;
import de.bebetter.nutrition.domain.Preferences;
import de.bebetter.nutrition.domain.Targets;
import de.bebetter.nutrition.profile.ProfileClient;
import de.bebetter.nutrition.profile.TrainingProfile;
import de.bebetter.nutrition.web.ApiException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NutritionService {

    /** Version des KI-Hinweises; bei geändertem Text erhöhen, dann wird erneut gefragt. 2: Groq als Ausweich-KI. */
    public static final int CONSENT_VERSION = 3;
    static final String USE_PLAN = "plan";
    static final String USE_PHOTO = "photo";
    /** Erlaubte Abweichung der KI-Summe vom Kalorienziel */
    static final double TOLERANCE = 0.10;

    public record Usage(int plansLeft, int plansPerDay, int photosLeft, int photosPerDay) {
    }

    public record Status(boolean consentGiven, OffsetDateTime consentAt, int consentVersion,
                         Preferences preferences, Usage usage, String model) {
    }

    public record Today(LocalDate date, Targets targets, Macros eaten, List<LogEntry> entries, Plan plan,
                        Usage usage, int water) {
    }

    /** So weit zurück darf man ein Tagebuch ansehen (Tage). */
    static final int MAX_DAYS_BACK = 60;
    static final int MAX_WATER_GLASSES = 30;

    private final NutritionStore store;
    private final ProfileClient profiles;
    private final TargetCalculator calculator;
    private final NutritionAi ai;
    private final NutritionProperties props;
    private final Clock clock;
    private final MealImages images;

    public NutritionService(NutritionStore store, ProfileClient profiles, TargetCalculator calculator,
                            NutritionAi ai, NutritionProperties props, Clock clock, MealImages images) {
        this.images = images;
        this.store = store;
        this.profiles = profiles;
        this.calculator = calculator;
        this.ai = ai;
        this.props = props;
        this.clock = clock;
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    public Status status(long userId) {
        Optional<OffsetDateTime> consent = store.consentAt(userId, CONSENT_VERSION);
        return new Status(consent.isPresent(), consent.orElse(null), CONSENT_VERSION,
                store.preferences(userId).orElse(null), usage(userId), ai.modelName());
    }

    public Status giveConsent(long userId) {
        store.saveConsent(userId, CONSENT_VERSION, OffsetDateTime.now(clock));
        return status(userId);
    }

    public Status withdrawConsent(long userId) {
        store.withdrawConsent(userId);
        return status(userId);
    }

    public java.util.Map<String, Object> export(long userId) {
        return store.export(userId);
    }

    @Transactional
    public void deleteUser(long userId) {
        store.deleteUser(userId);
    }

    public Preferences savePreferences(long userId, Preferences p) {
        if (p == null || p.diet() == null || p.dailyActivity() == null)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please check your input.",
                    Map.of("diet", "Please choose a diet and your daily activity."));
        if (p.mealsPerDay() < 3 || p.mealsPerDay() > 5)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please check your input.",
                    Map.of("mealsPerDay", "Choose 3 to 5 meals per day."));
        List<String> dislikes = InputGuard.dislikes(p.dislikes());
        Preferences clean = new Preferences(p.diet(),
                p.allergies() == null ? java.util.EnumSet.noneOf(de.bebetter.nutrition.domain.Allergen.class)
                        : p.allergies(),
                String.join(", ", dislikes), p.mealsPerDay(), p.dailyActivity());
        store.savePreferences(userId, clean, OffsetDateTime.now(clock));
        return clean;
    }

    public Targets targets(long userId, String token) {
        Preferences prefs = requirePreferences(userId);
        TrainingProfile profile = profiles.load(token);
        return calculator.calculate(profile, prefs.dailyActivity());
    }

    /** Ein Tag des Verlaufs; Tage ohne Eintrag mit 0 kcal und logged = false. */
    public record HistoryDay(LocalDate date, Macros eaten, boolean logged) {
    }

    /** Verlauf der letzten {@code days} Tage bis heute (7 bis 31), älteste zuerst. Nur lesen. */
    public List<HistoryDay> history(long userId, int days) {
        int count = Math.max(7, Math.min(31, days));
        LocalDate to = today();
        LocalDate from = to.minusDays(count - 1L);
        var totals = store.dailyTotals(userId, from, to);
        List<HistoryDay> list = new java.util.ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            Macros m = totals.get(d);
            list.add(new HistoryDay(d, m == null ? Macros.ZERO : m, m != null));
        }
        return list;
    }

    public Today overview(long userId, String token) {
        return overview(userId, token, null);
    }

    /** Übersicht für heute oder (nur ansehen) für einen früheren Tag, bis {@value #MAX_DAYS_BACK} Tage zurück. */
    public Today overview(long userId, String token, LocalDate requested) {
        LocalDate now = today();
        LocalDate day = requested == null ? now : requested;
        if (day.isAfter(now) || day.isBefore(now.minusDays(MAX_DAYS_BACK)))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please choose a day from the last " + MAX_DAYS_BACK + " days.");
        Targets targets = targets(userId, token);
        List<LogEntry> entries = store.entries(userId, day);
        Macros eaten = entries.stream().map(LogEntry::macros).reduce(Macros.ZERO, Macros::plus);
        return new Today(day, targets, eaten, entries, store.latestPlan(userId, day).orElse(null), usage(userId),
                store.water(userId, day));
    }

    /** Wasser heute: Anzahl Gläser setzen (0 bis {@value #MAX_WATER_GLASSES}). */
    public int setWater(long userId, Integer glasses) {
        if (glasses == null || glasses < 0 || glasses > MAX_WATER_GLASSES)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please check your input.");
        store.setWater(userId, today(), glasses);
        return glasses;
    }

    /** Zuletzt gegessen (je Gericht der neueste Eintrag), zum schnellen Wiedereintragen. */
    public List<LogEntry> recent(long userId) {
        return store.recent(userId, 8);
    }

    /** Mahlzeit nach Uhrzeit, wenn der Nutzer keine wählt. */
    MealSlot slotFor(OffsetDateTime at) {
        int hour = at.atZoneSameInstant(clock.getZone()).getHour();
        if (hour >= 5 && hour < 11) return MealSlot.BREAKFAST;
        if (hour >= 11 && hour < 15) return MealSlot.LUNCH;
        if (hour >= 15 && hour < 18) return MealSlot.SNACK;
        return hour >= 18 ? MealSlot.DINNER : MealSlot.SNACK;
    }

    /** Erstellt einen neuen Tagesplan. Scheitert die KI, zählt die Anfrage nicht (Rollback). */
    @Transactional
    public Plan createPlan(long userId, String token) {
        requireConsent(userId);
        Preferences prefs = requirePreferences(userId);
        Targets targets = calculator.calculate(profiles.load(token), prefs.dailyActivity());
        LocalDate day = today();
        if (!store.tryUse(userId, day, USE_PLAN, props.plansPerDay()))
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "You have used all " + props.plansPerDay() + " meal idea sets for today. Try again tomorrow.");
        useGlobal(day);

        MealPlanRequest request = new MealPlanRequest(targets.daily(), slots(targets.daily(), prefs.mealsPerDay()),
                targets.goal(), prefs.diet(), prefs.allergies(), InputGuard.dislikes(prefs.dislikes()),
                day.getDayOfYear() + store.plansOn(userId, day));
        List<Meal> meals;
        try {
            meals = ai.planMeals(request);
        } catch (NoMealFitsException e) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "No " + e.slot().code() + " fits your preferences. Please remove a dislike or allergy.");
        } catch (AiUnavailableException e) {
            throw aiDown(e);
        }
        check(meals, targets.daily());
        meals = meals.stream().map(m -> m.withImage(images.find(m.imageQuery()))).toList();
        long id = store.savePlan(userId, day, targets.daily(), ai.modelName(), meals, OffsetDateTime.now(clock));
        return store.latestPlan(userId, day).filter(p -> p.id() == id).orElseThrow();
    }

    static final String GLOBAL_LIMIT_MESSAGE =
            "The AI has reached its limit for today. Please try again tomorrow. You can still add food manually.";

    /**
     * Gemeinsames Tageslimit aller Nutzer. Erst nach dem Nutzerlimit geprüft, damit ein Nutzer über seinem
     * Limit das gemeinsame nicht verbraucht. Scheitert es, wird die Transaktion samt Nutzerzähler zurückgerollt.
     */
    private void useGlobal(LocalDate day) {
        if (!store.tryUseGlobal(day, props.aiRequestsPerDay()))
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, GLOBAL_LIMIT_MESSAGE);
    }

    /** Erlaubte Gramm-Angabe für ein Foto (optional) */
    static final int MIN_PHOTO_GRAMS = 10;
    static final int MAX_PHOTO_GRAMS = 3000;

    /**
     * Schätzt ein Essensfoto. Gespeichert wird nichts; scheitert die KI, zählt die Anfrage nicht.
     * grams: optionale Gesamtmenge laut Nutzer, hilft der KI bei der Portion.
     */
    @Transactional
    public PhotoEstimate estimatePhoto(long userId, byte[] image, String contentType, Integer grams) {
        requireConsent(userId);
        if (grams != null && (grams < MIN_PHOTO_GRAMS || grams > MAX_PHOTO_GRAMS))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please enter the weight as a number between 10 and 3000 g.");
        String mime = PhotoCheck.mimeType(image, contentType);
        if (!store.tryUse(userId, today(), USE_PHOTO, props.photosPerDay()))
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "You have used all " + props.photosPerDay() + " photo estimates for today. "
                            + "You can still add food manually.");
        useGlobal(today());
        try {
            return ai.estimatePhoto(image, mime, grams);
        } catch (NotFoodException e) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "I couldn't recognize any food on this photo. Please try another one.");
        } catch (AiUnavailableException e) {
            throw aiDown(e);
        }
    }

    private static ApiException aiDown(AiUnavailableException e) {
        return switch (e.reason()) {
            case RATE_LIMITED -> new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "The AI's free limit is reached for now. Please try again in a few minutes. "
                            + "This try was not counted.");
            case OVERLOADED -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The AI is very busy right now. Please try again in a minute. This try was not counted.");
            case OTHER -> new ApiException(HttpStatus.BAD_GATEWAY,
                    "The AI is not available right now. Please try again. This try was not counted.");
        };
    }

    public LogEntry markEaten(long userId, long planId, long mealId) {
        Meal meal = store.meal(userId, planId, mealId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Meal not found."));
        LocalDate day = today();
        String imageUrl = meal.image() == null ? null : meal.image().url();
        OffsetDateTime at = OffsetDateTime.now(clock);
        long id = store.addEntry(userId, day, EntrySource.PLAN, meal.name(), meal.macros(), null, at, null, imageUrl,
                meal.slot());
        return new LogEntry(id, day, EntrySource.PLAN, meal.name(), meal.macros(), null, imageUrl, meal.slot(), at);
    }

    public LogEntry addManual(long userId, String description, Macros macros) {
        return addEntry(userId, description, macros, EntrySource.MANUAL, null, null, null);
    }

    static final int MAX_THUMBNAIL_BYTES = 40_000;

    /** Vorschaubild eines Fotos: Base64 (optional als data:-URL), nur JPEG, höchstens 40 KB, sonst Fehler */
    static byte[] thumbnail(String base64) {
        if (base64 == null || base64.isBlank()) return null;
        String raw = base64.startsWith("data:") ? base64.substring(base64.indexOf(',') + 1) : base64;
        byte[] data;
        try {
            data = java.util.Base64.getDecoder().decode(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The preview image is invalid.");
        }
        if (data.length > MAX_THUMBNAIL_BYTES || !"image/jpeg".equals(PhotoCheck.mimeType(data, null)))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The preview image is invalid.");
        return data;
    }

    /** Eintrag von Hand oder aus einer geprüften Fotoschätzung (source photo + confidence). */
    public LogEntry addEntry(long userId, String description, Macros macros, EntrySource source, String confidence,
                             String thumbnailBase64, String slotCode) {
        if (source == EntrySource.PLAN)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid input.");
        String conf = source == EntrySource.PHOTO && confidence != null && List.of("low", "medium", "high").contains(confidence)
                ? confidence : null;
        String text = description == null ? "" : description.trim().replaceAll("\\s+", " ");
        if (text.isEmpty() || text.length() > 120)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please check your input.",
                    Map.of("description", "Enter what you ate (up to 120 characters)."));
        if (macros == null || macros.kcal() < 0 || macros.kcal() > 5000 || macros.proteinG() < 0
                || macros.proteinG() > 500 || macros.carbsG() < 0 || macros.carbsG() > 1000
                || macros.fatG() < 0 || macros.fatG() > 500)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please check your input.",
                    Map.of("kcal", "Enter realistic values (kcal 0–5000, grams 0–500)."));
        // Vorschaubild nur für Foto-Einträge
        byte[] thumb = source == EntrySource.PHOTO ? thumbnail(thumbnailBase64) : null;
        LocalDate day = today();
        OffsetDateTime at = OffsetDateTime.now(clock);
        MealSlot slot = slotCode == null || slotCode.isBlank() ? slotFor(at) : parseSlot(slotCode);
        long id = store.addEntry(userId, day, source, text, macros, conf, at, thumb, null, slot);
        return new LogEntry(id, day, source, text, macros, conf, NutritionStore.image(thumb, null), slot, at);
    }

    private static MealSlot parseSlot(String code) {
        try {
            return MealSlot.fromCode(code);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid input.");
        }
    }

    public void deleteEntry(long userId, long entryId) {
        if (!store.deleteEntry(userId, entryId))
            throw new ApiException(HttpStatus.NOT_FOUND, "Entry not found.");
    }

    /** Kennzahlen für das Admin-Dashboard des Haupt-Backends (nur Zahlen). */
    public record AdminStats(LocalDate day, String model, int aiLimit, int aiUsed, int plansToday, int photosToday,
                             long meals, long mealsToday, long usersWithMeals,
                             java.util.List<DayCount> aiPerDay) {}

    public record DayCount(LocalDate date, int count) {}

    public AdminStats adminStats() {
        LocalDate day = today();
        var c = store.adminCounts(day, 14);
        var perDay = new java.util.ArrayList<DayCount>();
        for (int i = 13; i >= 0; i--) {
            LocalDate d = day.minusDays(i);
            perDay.add(new DayCount(d, c.aiPerDay().getOrDefault(d, 0)));
        }
        return new AdminStats(day, ai.modelName(), props.aiRequestsPerDay(), c.aiUsed(), c.plansToday(),
                c.photosToday(), c.meals(), c.mealsToday(), c.usersWithMeals(), perDay);
    }

    public Usage usage(long userId) {
        LocalDate day = today();
        return new Usage(
                Math.max(0, props.plansPerDay() - store.used(userId, day, USE_PLAN)), props.plansPerDay(),
                Math.max(0, props.photosPerDay() - store.used(userId, day, USE_PHOTO)), props.photosPerDay());
    }

    /** Verteilt das Tagesziel auf die Mahlzeiten (Prozent der kcal). */
    static List<MealPlanRequest.SlotTarget> slots(Macros daily, int mealsPerDay) {
        List<MealSlot> order;
        int[] percent;
        switch (mealsPerDay) {
            case 3 -> {
                order = List.of(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.DINNER);
                percent = new int[] {30, 40, 30};
            }
            case 5 -> {
                order = List.of(MealSlot.BREAKFAST, MealSlot.SNACK, MealSlot.LUNCH, MealSlot.SNACK, MealSlot.DINNER);
                percent = new int[] {25, 10, 30, 10, 25};
            }
            default -> {
                order = List.of(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.SNACK, MealSlot.DINNER);
                percent = new int[] {25, 35, 10, 30};
            }
        }
        List<MealPlanRequest.SlotTarget> slots = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) {
            double share = percent[i] / 100.0;
            slots.add(new MealPlanRequest.SlotTarget(order.get(i), new Macros(
                    (int) Math.round(daily.kcal() * share), (int) Math.round(daily.proteinG() * share),
                    (int) Math.round(daily.carbsG() * share), (int) Math.round(daily.fatG() * share))));
        }
        return slots;
    }

    /** Die KI darf Gerichte vorschlagen, aber die Summe muss zum berechneten Ziel passen. */
    static void check(List<Meal> meals, Macros target) {
        int kcal = meals.stream().mapToInt(m -> m.macros().kcal()).sum();
        boolean invalid = meals.isEmpty() || meals.stream().anyMatch(m -> m.macros().kcal() <= 0)
                || Math.abs(kcal - target.kcal()) > target.kcal() * TOLERANCE;
        if (invalid)
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "The AI suggestion did not match your targets. Please try again.");
    }

    private void requireConsent(long userId) {
        if (store.consentAt(userId, CONSENT_VERSION).isEmpty())
            throw new ApiException(HttpStatus.CONFLICT, "Please read and accept the AI notice first.");
    }

    private Preferences requirePreferences(long userId) {
        return store.preferences(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Please set your nutrition preferences first."));
    }
}
