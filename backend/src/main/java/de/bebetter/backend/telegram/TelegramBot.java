package de.bebetter.backend.telegram;

import de.bebetter.backend.dto.PlanResponse;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.security.TokenService;
import de.bebetter.backend.service.PlanService;
import de.bebetter.backend.service.RecordService;
import de.bebetter.backend.web.ApiException;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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
    record Pending(long chatId, long userId, NutritionClient.Estimate base, double factor, Instant expires,
                   String fileId) {
        NutritionClient.Estimate estimate() {
            return factor == 1.0 ? base : new NutritionClient.Estimate(base.dish(), scale(base.kcal(), factor),
                    scale(base.protein(), factor), scale(base.carbs(), factor), scale(base.fat(), factor), base.confidence());
        }

        private static int scale(int value, double factor) {
            return (int) Math.round(value * factor);
        }
    }

    private static final double[] PORTIONS = {0.5, 1.0, 1.5};
    private static final int MAX_GIFS = 8;

    private final TelegramApi api;
    private final TelegramLinks links;
    private final PlanService plans;
    private final RecordService records;
    private final UserRepository users;
    private final TokenService tokens;
    private final NutritionClient nutrition;
    private final TelegramProperties props;
    private final Clock clock;
    private final Map<String, Pending> pending = new ConcurrentHashMap<>();
    /** Chat → Foto-Schätzung, für die der Nutzer gerade eine Menge in Gramm schreiben soll. */
    private final Map<Long, String> awaitingGrams = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public TelegramBot(TelegramApi api, TelegramLinks links, PlanService plans, RecordService records, UserRepository users,
                       TokenService tokens, NutritionClient nutrition, TelegramProperties props, Clock clock) {
        this.api = api;
        this.links = links;
        this.plans = plans;
        this.records = records;
        this.users = users;
        this.tokens = tokens;
        this.nutrition = nutrition;
        this.props = props;
        this.clock = clock;
    }

    public void handle(TelegramUpdate u) {
        // Sprache: im Konto gewählt (App-Settings oder /language), sonst die Sprache von Telegram, sonst Englisch
        String telegramLang = TelegramTexts.language(u.languageCode());
        Optional<TelegramLinks.Link> known = u.privateChat() ? links.byChat(u.chatId()) : Optional.empty();
        String lang = known.flatMap(l -> links.accountLanguage(l.userId())).orElse(telegramLang);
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
        String command = text.startsWith("/") ? text.split("\\s+")[0].replaceFirst("@.*$", "").toLowerCase()
                : MENU_LABELS.getOrDefault(text, "");
        String argument = text.contains(" ") ? text.substring(text.indexOf(' ') + 1).trim() : "";

        if (command.equals("/start") && !argument.isEmpty()) {
            Optional<Long> user = links.redeem(argument, u.chatId(), telegramLang);
            if (user.isEmpty()) {
                api.send(u.chatId(), t(lang, "code_invalid"), List.of());
                return;
            }
            // Beim Verbinden: Sprache des Kontos, sonst die von Telegram; gleich darunter die Sprachwahl
            String linkedLang = links.accountLanguage(user.get()).orElse(telegramLang);
            api.send(u.chatId(), t(linkedLang, "linked", TelegramLinks.DEFAULT_REMINDER_HOUR)
                    + "\n\n" + t(linkedLang, "language_ask", TelegramTexts.NAMES.get(linkedLang)), languageButtons(linkedLang));
            menu(u.chatId(), linkedLang);
            return;
        }
        Optional<TelegramLinks.Link> link = known;
        if (link.isEmpty()) {
            api.send(u.chatId(), t(lang, "not_linked", appUrl("/profile/settings")), List.of());
            return;
        }
        links.setLanguage(u.chatId(), telegramLang);
        api.setMenuRows(u.chatId(), menuRows(lang));
        long userId = link.get().userId();
        if (u.photoFileId() != null) {
            awaitingGrams.remove(u.chatId());
            photo(u, userId, lang, u.photoFileId(), grams(u.text()));
            return;
        }
        String awaiting = awaitingGrams.get(u.chatId());
        if (awaiting != null && command.isEmpty()) {
            Integer amount = grams(text);
            if (amount == null) {
                api.send(u.chatId(), t(lang, "grams_invalid"), List.of());
                return;
            }
            Pending old = pending.remove(awaiting);
            awaitingGrams.remove(u.chatId());
            if (old == null || old.expires().isBefore(Instant.now(clock))) {
                api.send(u.chatId(), t(lang, "expired"), List.of());
                return;
            }
            photo(u, userId, lang, old.fileId(), amount);
            return;
        }
        awaitingGrams.remove(u.chatId());
        switch (command) {
            case "/today" -> {
                api.send(u.chatId(), today(userId, lang), todayButtons(lang));
                exerciseGifs(u.chatId(), userId, lang);
            }
            case "/week" -> api.send(u.chatId(), week(userId, lang), openButtons(lang));
            case "/reminder" -> api.send(u.chatId(), reminder(userId, argument, lang), List.of());
            case "/stop" -> {
                links.unlinkChat(u.chatId());
                api.send(u.chatId(), t(lang, "stopped"), List.of());
            }
            case "/start", "/help" -> {
                api.send(u.chatId(), t(lang, "help") + "\n\n" + t(lang, "help_more"), openButtons(lang));
                if (command.equals("/start")) menu(u.chatId(), lang);
            }
            case "/menu" -> menu(u.chatId(), lang);
            case "/language" -> api.send(u.chatId(), t(lang, "language_ask", TelegramTexts.NAMES.get(lang)), languageButtons(lang));
            case "/photohint" -> api.send(u.chatId(), t(lang, "photo_hint"), List.of());
            default -> api.send(u.chatId(), t(lang, "unknown"), List.of());
        }
    }

    String today(long userId, String lang) {
        Optional<PlanResponse> plan = plan(userId);
        if (plan.isEmpty()) return t(lang, "no_plan", appUrl("/training"));
        Optional<PlanResponse.Session> session = todaysSession(plan.get());
        if (session.isEmpty()) return t(lang, "rest_day");
        PlanResponse.Session s = session.get();
        String exercises = s.exercises().stream().map(TelegramBot::exerciseLine).collect(Collectors.joining("\n\n"));
        return t(lang, "today", esc(s.label()), t(lang, "status_" + s.status()), exercises, appUrl("/training"));
    }

    /** Je Übung das Ausführungs-GIF mit Namen und Vorgabe, wie in der App. Fehlt eins oder lädt Telegram es nicht, bleibt es weg. */
    private void exerciseGifs(long chatId, long userId, String lang) {
        plan(userId).flatMap(TelegramBot::todaysSession).ifPresent(s -> {
            int sent = 0;
            for (PlanResponse.Exercise e : s.exercises()) {
                if (e.imageUrl() == null || e.imageUrl().isBlank() || sent >= MAX_GIFS) continue;
                try {
                    api.sendAnimation(chatId, e.imageUrl(), exerciseLine(e));
                    sent++;
                } catch (RuntimeException ex) {
                    logFailure("sendAnimation", ex, props.botToken());
                }
            }
        });
    }

    /** Texte der Menü-Tasten (alle Sprachen) → Befehl. */
    private static final Map<String, String> MENU_LABELS = new java.util.HashMap<>();

    static {
        for (String l : TelegramTexts.LANGUAGES) {
            MENU_LABELS.put(TelegramTexts.get(l, "kb_today"), "/today");
            MENU_LABELS.put(TelegramTexts.get(l, "kb_week"), "/week");
            MENU_LABELS.put(TelegramTexts.get(l, "kb_photo"), "/photohint");
            MENU_LABELS.put(TelegramTexts.get(l, "kb_help"), "/help");
        }
    }

    /** Sprachwahl als Tasten, je zwei in einer Zeile, jede Sprache in ihrem eigenen Namen; die aktuelle mit ✓. */
    private static List<TelegramApi.Button> languageButtons(String current) {
        List<TelegramApi.Button> buttons = new ArrayList<>();
        for (int i = 0; i < TelegramTexts.LANGUAGES.size(); i++) {
            String code = TelegramTexts.LANGUAGES.get(i);
            String label = (code.equals(current) ? "✓ " : "") + TelegramTexts.NAMES.get(code);
            buttons.add(new TelegramApi.Button(label, "lang:" + code).inRow(i / 2));
        }
        return buttons;
    }

    private static List<List<String>> menuRows(String lang) {
        return List.of(
                List.of(t(lang, "kb_today"), t(lang, "kb_week")),
                List.of(t(lang, "kb_photo"), t(lang, "kb_help")));
    }

    private void menu(long chatId, String lang) {
        api.sendMenu(chatId, t(lang, "keyboard_on"), menuRows(lang));
    }

    /** Knöpfe unter dem heutigen Training: Website in Telegram öffnen, Woche, Wasser. */
    private List<TelegramApi.Button> todayButtons(String lang) {
        List<TelegramApi.Button> buttons = new ArrayList<>(openButtons(lang));
        buttons.add(new TelegramApi.Button(t(lang, "btn_week"), "cmd:week").inRow(1));
        return buttons;
    }

    private List<TelegramApi.Button> openButtons(String lang) {
        String url = props.webAppUrl();
        return url == null ? List.of() : List.of(TelegramApi.Button.webApp(t(lang, "btn_open"), url + "/training", 0));
    }

    /** Streak, Trainings dieser Woche. */
    String stats(long userId, String lang) {
        int streak = records.progress(userId, 4).streak();
        String week = plan(userId).map(p -> {
            long done = p.sessions().stream().filter(s -> "DONE".equals(s.status())).count();
            return t(lang, "stats_week", done, p.sessions().size());
        }).orElse(t(lang, "stats_no_plan"));
        return t(lang, "stats", streak, week);
    }

    /** Wochenbericht (Sonntag): erledigte Einheiten und Streak. */
    public String weeklyReport(long userId, String lang) {
        return t(lang, "report", stats(userId, lang));
    }

    String week(long userId, String lang) {
        Optional<PlanResponse> plan = plan(userId);
        if (plan.isEmpty()) return t(lang, "no_plan", appUrl("/training"));
        List<PlanResponse.Session> sessions = plan.get().sessions();
        long done = sessions.stream().filter(s -> "DONE".equals(s.status())).count();
        String lines = sessions.stream()
                .map(s -> statusIcon(s.status()) + " " + (s.date() == null ? "" : s.date().format(DAY) + " · ")
                        + "<b>" + esc(s.label()) + "</b> – " + t(lang, "status_" + s.status()))
                .collect(Collectors.joining("\n"));
        return t(lang, "week", done, sessions.size(), lines);
    }

    /** Erinnerungstext, wenn heute ein offenes Training ansteht, sonst leer. */
    Optional<String> reminderText(long userId, String lang) {
        return plan(userId).flatMap(TelegramBot::todaysSession)
                .filter(s -> "OPEN".equals(s.status()) || "IN_PROGRESS".equals(s.status()))
                .map(s -> t(lang, "reminder", esc(s.label()), s.exercises().size()));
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

    private void photo(TelegramUpdate u, long userId, String lang, String fileId, Integer grams) {
        var user = users.findById(userId);
        if (user.isEmpty()) {
            links.unlinkChat(u.chatId());
            return;
        }
        api.send(u.chatId(), t(lang, "photo_wait"), List.of());
        try {
            byte[] bytes = api.download(fileId);
            NutritionClient.Estimate e = grams == null ? nutrition.estimate(tokens.create(user.get()), bytes, lang)
                    : nutrition.estimate(tokens.create(user.get()), bytes, lang, grams);
            String id = newPendingId();
            pending.values().removeIf(p -> p.expires().isBefore(Instant.now(clock)));
            Pending p = new Pending(u.chatId(), userId, e, 1.0, Instant.now(clock).plus(PENDING_VALIDITY), fileId);
            pending.put(id, p);
            api.send(u.chatId(), photoText(p, lang), photoButtons(id, 1.0, lang));
        } catch (NutritionClient.NutritionException e) {
            api.send(u.chatId(), t(lang, "photo_error", esc(e.getMessage())), List.of());
        }
    }

    /** Menge aus der Bildunterschrift: "250", "250g", "250 g". Alles andere: keine Angabe. */
    static Integer grams(String caption) {
        if (caption == null) return null;
        var m = java.util.regex.Pattern.compile("^\\s*(\\d{1,4})\\s*(g|gr|gramm|г|гр)?\\s*$",
                java.util.regex.Pattern.CASE_INSENSITIVE).matcher(caption);
        if (!m.matches()) return null;
        int value = Integer.parseInt(m.group(1));
        return value >= 1 && value <= 5000 ? value : null;
    }

    private String photoText(Pending p, String lang) {
        var e = p.estimate();
        return t(lang, "photo_result", esc(e.dish()), e.kcal(), e.protein(), e.carbs(), e.fat(), t(lang, "conf_" + e.confidence()));
    }

    private List<TelegramApi.Button> photoButtons(String id, double factor, String lang) {
        List<TelegramApi.Button> buttons = new ArrayList<>();
        buttons.add(new TelegramApi.Button(t(lang, "btn_save"), "save:" + id));
        buttons.add(new TelegramApi.Button(t(lang, "btn_drop"), "drop:" + id));
        for (double portion : PORTIONS) {
            String label = portion == 0.5 ? "½" : portion == 1.0 ? "1×" : "1½";
            buttons.add(new TelegramApi.Button(portion == factor ? "• " + label : label,
                    "scale:" + id + ":" + portion).inRow(1));
        }
        buttons.add(new TelegramApi.Button(t(lang, "btn_grams"), "grams:" + id).inRow(2));
        return buttons;
    }

    private void callback(TelegramUpdate u, String lang) {
        String[] parts = u.callbackData().split(":", 3);
        if (parts.length < 2) return;
        long userId = links.byChat(u.chatId()).map(TelegramLinks.Link::userId).orElse(-1L);
        if (userId < 0) {
            api.send(u.chatId(), t(lang, "expired"), List.of());
            return;
        }
        switch (parts[0]) {
            case "lang" -> {
                String chosen = TelegramTexts.supported(parts[1]);
                if (chosen == null) return;
                links.setAccountLanguage(userId, chosen);
                api.send(u.chatId(), t(chosen, "language_set"), List.of());
                menu(u.chatId(), chosen);   // Menü-Tasten in der neuen Sprache
                return;
            }
            case "cmd" -> {
                if (parts[1].equals("week")) api.send(u.chatId(), week(userId, lang), openButtons(lang));
                return;
            }
            case "grams" -> {
                Pending p = pending.get(parts[1]);
                if (p == null || p.chatId() != u.chatId() || p.expires().isBefore(Instant.now(clock))) {
                    api.send(u.chatId(), t(lang, "expired"), List.of());
                    return;
                }
                awaitingGrams.put(u.chatId(), parts[1]);
                api.send(u.chatId(), t(lang, "grams_prompt"), List.of());
                return;
            }
            case "scale" -> {
                Pending p = pending.get(parts[1]);
                if (p == null || p.chatId() != u.chatId() || p.expires().isBefore(Instant.now(clock)) || parts.length < 3) {
                    api.send(u.chatId(), t(lang, "expired"), List.of());
                    return;
                }
                double factor;
                try {
                    factor = Double.parseDouble(parts[2]);
                } catch (NumberFormatException e) {
                    return;
                }
                if (java.util.Arrays.stream(PORTIONS).noneMatch(x -> x == factor)) return;
                Pending scaled = new Pending(p.chatId(), p.userId(), p.base(), factor, p.expires(), p.fileId());
                pending.put(parts[1], scaled);
                if (u.messageId() != 0)
                    api.edit(u.chatId(), u.messageId(), photoText(scaled, lang), photoButtons(parts[1], factor, lang));
                return;
            }
            default -> { }
        }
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
            api.send(u.chatId(), t(lang, "photo_error", esc(e.getMessage())), List.of());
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
        String line = "▪️ <b>" + esc(e.name()) + "</b>\n      " + e.sets() + " × " + reps;
        if (e.weight() != null && e.weight().compareTo(BigDecimal.ZERO) > 0)
            line += " · " + e.weight().stripTrailingZeros().toPlainString() + " kg";
        return line;
    }

    private static String statusIcon(String status) {
        return switch (status) {
            case "DONE" -> "✅";
            case "PARTIAL" -> "🟡";
            case "IN_PROGRESS" -> "▶️";
            case "FAILED" -> "❌";
            default -> "⚪";
        };
    }

    /** Für Telegram-HTML: Zeichen mit Sonderbedeutung ersetzen. */
    static String esc(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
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
