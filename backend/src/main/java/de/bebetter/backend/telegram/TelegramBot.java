package de.bebetter.backend.telegram;

import de.bebetter.backend.dto.PlanResponse;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.security.TokenService;
import de.bebetter.backend.service.PlanService;
import de.bebetter.backend.web.ApiException;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Antwortet auf Nachrichten an den Bot: Konto verknüpfen (/start CODE), heutiges Training, Woche,
 * Erinnerungszeit, trennen und Foto einer Mahlzeit → Kalorienschätzung über den Ernährungsdienst.
 */
@Service
public class TelegramBot {

    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);
    static final Duration PENDING_VALIDITY = Duration.ofMinutes(30);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.");

    /** Foto-Schätzung, die auf "Eintragen" oder "Verwerfen" wartet. */
    record Pending(long chatId, long userId, NutritionClient.Estimate estimate, Instant expires) {}

    private final TelegramApi api;
    private final TelegramLinks links;
    private final PlanService plans;
    private final UserRepository users;
    private final TokenService tokens;
    private final NutritionClient nutrition;
    private final TelegramProperties props;
    private final Clock clock;
    private final Map<String, Pending> pending = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public TelegramBot(TelegramApi api, TelegramLinks links, PlanService plans, UserRepository users,
                       TokenService tokens, NutritionClient nutrition, TelegramProperties props, Clock clock) {
        this.api = api;
        this.links = links;
        this.plans = plans;
        this.users = users;
        this.tokens = tokens;
        this.nutrition = nutrition;
        this.props = props;
        this.clock = clock;
    }

    public void handle(TelegramUpdate u) {
        String lang = TelegramTexts.language(u.languageCode());
        if (!u.privateChat()) {
            if (u.text() != null && u.text().startsWith("/")) api.send(u.chatId(), t(lang, "private_only"), List.of());
            return;
        }
        if (u.callbackData() != null) {
            api.answerCallback(u.callbackId());
            callback(u, lang);
            return;
        }
        String text = u.text() == null ? "" : u.text().trim();
        String command = text.startsWith("/") ? text.split("\\s+")[0].replaceFirst("@.*$", "").toLowerCase() : "";
        String argument = text.contains(" ") ? text.substring(text.indexOf(' ') + 1).trim() : "";

        if (command.equals("/start") && !argument.isEmpty()) {
            Optional<Long> user = links.redeem(argument, u.chatId(), lang);
            api.send(u.chatId(), user.isPresent()
                    ? t(lang, "linked", TelegramLinks.DEFAULT_REMINDER_HOUR) : t(lang, "code_invalid"), List.of());
            return;
        }
        Optional<TelegramLinks.Link> link = links.byChat(u.chatId());
        if (link.isEmpty()) {
            api.send(u.chatId(), t(lang, "not_linked", appUrl("/profile/settings")), List.of());
            return;
        }
        links.setLanguage(u.chatId(), lang);
        long userId = link.get().userId();
        if (u.photoFileId() != null) {
            photo(u, userId, lang);
            return;
        }
        switch (command) {
            case "/today" -> api.send(u.chatId(), today(userId, lang), List.of());
            case "/week" -> api.send(u.chatId(), week(userId, lang), List.of());
            case "/reminder" -> api.send(u.chatId(), reminder(userId, argument, lang), List.of());
            case "/stop" -> {
                links.unlinkChat(u.chatId());
                api.send(u.chatId(), t(lang, "stopped"), List.of());
            }
            case "/start", "/help" -> api.send(u.chatId(), t(lang, "help"), List.of());
            default -> api.send(u.chatId(), t(lang, "unknown"), List.of());
        }
    }

    String today(long userId, String lang) {
        Optional<PlanResponse> plan = plan(userId);
        if (plan.isEmpty()) return t(lang, "no_plan", appUrl("/training"));
        Optional<PlanResponse.Session> session = todaysSession(plan.get());
        if (session.isEmpty()) return t(lang, "rest_day");
        PlanResponse.Session s = session.get();
        String exercises = s.exercises().stream().map(TelegramBot::exerciseLine).collect(Collectors.joining("\n"));
        return t(lang, "today", s.label(), t(lang, "status_" + s.status()), exercises, appUrl("/training"));
    }

    String week(long userId, String lang) {
        Optional<PlanResponse> plan = plan(userId);
        if (plan.isEmpty()) return t(lang, "no_plan", appUrl("/training"));
        List<PlanResponse.Session> sessions = plan.get().sessions();
        long done = sessions.stream().filter(s -> "DONE".equals(s.status())).count();
        String lines = sessions.stream()
                .map(s -> (s.date() == null ? "" : s.date().format(DAY) + " ") + s.label() + " – " + t(lang, "status_" + s.status()))
                .collect(Collectors.joining("\n"));
        return t(lang, "week", done, sessions.size(), lines);
    }

    /** Erinnerungstext, wenn heute ein offenes Training ansteht, sonst leer. */
    Optional<String> reminderText(long userId, String lang) {
        return plan(userId).flatMap(TelegramBot::todaysSession)
                .filter(s -> "OPEN".equals(s.status()) || "IN_PROGRESS".equals(s.status()))
                .map(s -> t(lang, "reminder", s.label(), s.exercises().size()));
    }

    private String reminder(long userId, String argument, String lang) {
        if (argument.equalsIgnoreCase("off") || argument.equalsIgnoreCase("aus")) {
            links.setReminder(userId, null);
            return t(lang, "reminder_off");
        }
        try {
            int hour = Integer.parseInt(argument.replaceFirst(":00$", ""));
            if (hour >= 0 && hour <= 23) {
                links.setReminder(userId, hour);
                return t(lang, "reminder_set", hour);
            }
        } catch (NumberFormatException ignored) {
            // unten: Hinweis zur Eingabe
        }
        return t(lang, "reminder_usage");
    }

    private void photo(TelegramUpdate u, long userId, String lang) {
        var user = users.findById(userId);
        if (user.isEmpty()) {
            links.unlinkChat(u.chatId());
            return;
        }
        api.send(u.chatId(), t(lang, "photo_wait"), List.of());
        try {
            byte[] bytes = api.download(u.photoFileId());
            NutritionClient.Estimate e = nutrition.estimate(tokens.create(user.get()), bytes, lang);
            String id = newPendingId();
            pending.values().removeIf(p -> p.expires().isBefore(Instant.now(clock)));
            pending.put(id, new Pending(u.chatId(), userId, e, Instant.now(clock).plus(PENDING_VALIDITY)));
            api.send(u.chatId(), t(lang, "photo_result", e.dish(), e.kcal(), e.protein(), e.carbs(), e.fat(),
                            t(lang, "conf_" + e.confidence())),
                    List.of(new TelegramApi.Button(t(lang, "btn_save"), "save:" + id),
                            new TelegramApi.Button(t(lang, "btn_drop"), "drop:" + id)));
        } catch (NutritionClient.NutritionException e) {
            api.send(u.chatId(), t(lang, "photo_error", e.getMessage()), List.of());
        }
    }

    private void callback(TelegramUpdate u, String lang) {
        String[] parts = u.callbackData().split(":", 2);
        if (parts.length != 2) return;
        Pending p = pending.remove(parts[1]);
        if (p == null || p.chatId() != u.chatId() || p.expires().isBefore(Instant.now(clock))) {
            api.send(u.chatId(), t(lang, "expired"), List.of());
            return;
        }
        if (parts[0].equals("drop")) {
            api.send(u.chatId(), t(lang, "dropped"), List.of());
            return;
        }
        // Chat könnte inzwischen getrennt oder mit einem anderen Konto verknüpft sein
        var link = links.byChat(u.chatId());
        var user = users.findById(p.userId());
        if (link.isEmpty() || link.get().userId() != p.userId() || user.isEmpty()) {
            api.send(u.chatId(), t(lang, "expired"), List.of());
            return;
        }
        try {
            nutrition.save(tokens.create(user.get()), p.estimate(), lang);
            api.send(u.chatId(), t(lang, "saved"), List.of());
        } catch (NutritionClient.NutritionException e) {
            api.send(u.chatId(), t(lang, "photo_error", e.getMessage()), List.of());
        }
    }

    private Optional<PlanResponse> plan(long userId) {
        try {
            return Optional.of(plans.current(userId));
        } catch (ApiException e) {
            return Optional.empty();
        }
    }

    private static Optional<PlanResponse.Session> todaysSession(PlanResponse plan) {
        return plan.sessions().stream().filter(s -> plan.today().equals(s.date())).findFirst();
    }

    static String exerciseLine(PlanResponse.Exercise e) {
        String reps = e.repTarget() != null ? String.valueOf(e.repTarget()) : e.reps();
        String line = "• " + e.name() + ": " + e.sets() + " × " + reps;
        if (e.weight() != null && e.weight().compareTo(BigDecimal.ZERO) > 0)
            line += " · " + e.weight().stripTrailingZeros().toPlainString() + " kg";
        return line;
    }

    private String newPendingId() {
        byte[] bytes = new byte[12];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private String appUrl(String path) {
        String base = props.appUrl() == null ? "" : props.appUrl().replaceAll("/+$", "");
        return base + path;
    }

    private static String t(String lang, String key, Object... args) {
        return TelegramTexts.get(lang, key, args);
    }

    /** Nur für Logs: Fehler ohne Bot-Token in der Meldung. */
    static String safe(Throwable e, String token) {
        String message = String.valueOf(e.getMessage());
        return token == null || token.isBlank() ? message : message.replace(token, "***");
    }

    static void logFailure(String what, Throwable e, String token) {
        log.warn("Telegram {} failed: {} {}", what, e.getClass().getSimpleName(), safe(e, token));
    }
}
