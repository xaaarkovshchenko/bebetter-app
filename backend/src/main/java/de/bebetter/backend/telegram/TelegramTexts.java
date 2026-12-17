package de.bebetter.backend.telegram;

import java.util.List;
import java.util.Map;

/** Texte des Bots in den Sprachen der App (EN, DE, RU, UK). Platzhalter wie in String.format. */
public final class TelegramTexts {

    private TelegramTexts() {}

    public static final List<String> LANGUAGES = List.of("en", "de", "ru", "uk");

    /** Telegram liefert z. B. "de", "en-US" oder "uk"; alles andere wird Englisch. */
    public static String language(String telegramCode) {
        if (telegramCode == null) return "en";
        String base = telegramCode.toLowerCase().split("[-_]")[0];
        return LANGUAGES.contains(base) ? base : "en";
    }

    public static String get(String language, String key, Object... args) {
        Map<String, String> texts = TEXTS.getOrDefault(language, TEXTS.get("en"));
        String text = texts.getOrDefault(key, TEXTS.get("en").get(key));
        return args.length == 0 ? text : String.format(text, args);
    }

    /** Befehlsmenü je Sprache: Befehl, Beschreibung. */
    public static List<String[]> commands(String language) {
        return List.of(
                new String[] {"today", get(language, "cmd_today")},
                new String[] {"week", get(language, "cmd_week")},
                new String[] {"reminder", get(language, "cmd_reminder")},
                new String[] {"help", get(language, "cmd_help")},
                new String[] {"stop", get(language, "cmd_stop")});
    }

    private static final Map<String, Map<String, String>> TEXTS = Map.of(
            "en", Map.ofEntries(
                    Map.entry("not_linked", "Hi! I'm the BeBetter bot. To connect your account, open the app: Profile → Settings → Telegram → Connect.\n%s"),
                    Map.entry("linked", "Done, your BeBetter account is connected. I'll remind you of your training at %d:00 on training days.\n\nSend me a photo of your meal and I'll estimate the calories.\n\n/today – today's training\n/week – this week\n/reminder 7 – reminder at 7:00, /reminder off\n/stop – disconnect"),
                    Map.entry("code_invalid", "This link has expired or was already used. Please create a new one in the app (Settings → Telegram)."),
                    Map.entry("help", "/today – today's training\n/week – this week\n/reminder 18 – daily reminder at 18:00 (/reminder off)\n/stop – disconnect Telegram\n\nSend a photo of a meal to estimate its calories."),
                    Map.entry("no_plan", "There is no training plan for this week yet. Open the app to create one:\n%s"),
                    Map.entry("rest_day", "No training today. Enjoy your rest day!"),
                    Map.entry("today", "Today: %s (%s)\n\n%s\n\nEnter your sets in the app: %s"),
                    Map.entry("week", "This week: %d of %d trainings done\n\n%s"),
                    Map.entry("status_DONE", "done"),
                    Map.entry("status_PARTIAL", "partly done"),
                    Map.entry("status_IN_PROGRESS", "started"),
                    Map.entry("status_OPEN", "open"),
                    Map.entry("conf_low", "low"),
                    Map.entry("conf_medium", "medium"),
                    Map.entry("conf_high", "high"),
                    Map.entry("status_FAILED", "missed"),
                    Map.entry("reminder", "Time to train! Today is %s with %d exercises.\n/today shows the details."),
                    Map.entry("reminder_set", "Reminder set for %d:00 on training days."),
                    Map.entry("reminder_off", "Reminder turned off."),
                    Map.entry("reminder_usage", "Send /reminder with an hour from 0 to 23, e.g. /reminder 18, or /reminder off."),
                    Map.entry("stopped", "Telegram is disconnected from your BeBetter account. You can connect again anytime in the app."),
                    Map.entry("unknown", "I didn't get that. /help shows what I can do."),
                    Map.entry("photo_wait", "Looking at your photo…"),
                    Map.entry("photo_result", "%s\n≈ %d kcal · protein %d g · carbs %d g · fat %d g\n(Estimate by AI, confidence: %s)\n\nAdd it to today's food diary?"),
                    Map.entry("btn_save", "✅ Add"),
                    Map.entry("btn_drop", "✖ Discard"),
                    Map.entry("saved", "Added to your food diary."),
                    Map.entry("dropped", "Discarded."),
                    Map.entry("expired", "This estimate has expired. Please send the photo again."),
                    Map.entry("photo_error", "Sorry, that didn't work: %s"),
                    Map.entry("error", "Sorry, something went wrong. Please try again later."),
                    Map.entry("private_only", "Please write to me in a private chat."),
                    Map.entry("cmd_today", "Today's training"),
                    Map.entry("cmd_week", "This week"),
                    Map.entry("cmd_reminder", "Daily reminder, e.g. /reminder 18"),
                    Map.entry("cmd_help", "What I can do"),
                    Map.entry("cmd_stop", "Disconnect Telegram")),
            "de", Map.ofEntries(
                    Map.entry("not_linked", "Hallo! Ich bin der BeBetter-Bot. Um dein Konto zu verbinden, öffne die App: Profil → Einstellungen → Telegram → Verbinden.\n%s"),
                    Map.entry("linked", "Fertig, dein BeBetter-Konto ist verbunden. An Trainingstagen erinnere ich dich um %d:00 Uhr.\n\nSchick mir ein Foto deiner Mahlzeit, dann schätze ich die Kalorien.\n\n/today – heutiges Training\n/week – diese Woche\n/reminder 7 – Erinnerung um 7:00, /reminder off\n/stop – trennen"),
                    Map.entry("code_invalid", "Dieser Link ist abgelaufen oder wurde schon benutzt. Bitte erstelle in der App einen neuen (Einstellungen → Telegram)."),
                    Map.entry("help", "/today – heutiges Training\n/week – diese Woche\n/reminder 18 – tägliche Erinnerung um 18:00 (/reminder off)\n/stop – Telegram trennen\n\nSchick ein Foto einer Mahlzeit, um die Kalorien zu schätzen."),
                    Map.entry("no_plan", "Für diese Woche gibt es noch keinen Trainingsplan. Erstelle ihn in der App:\n%s"),
                    Map.entry("rest_day", "Heute ist kein Training. Genieß deinen Ruhetag!"),
                    Map.entry("today", "Heute: %s (%s)\n\n%s\n\nSätze in der App eintragen: %s"),
                    Map.entry("week", "Diese Woche: %d von %d Trainings erledigt\n\n%s"),
                    Map.entry("status_DONE", "erledigt"),
                    Map.entry("status_PARTIAL", "teilweise"),
                    Map.entry("status_IN_PROGRESS", "begonnen"),
                    Map.entry("status_OPEN", "offen"),
                    Map.entry("conf_low", "niedrig"),
                    Map.entry("conf_medium", "mittel"),
                    Map.entry("conf_high", "hoch"),
                    Map.entry("status_FAILED", "verpasst"),
                    Map.entry("reminder", "Zeit fürs Training! Heute steht %s mit %d Übungen an.\n/today zeigt die Details."),
                    Map.entry("reminder_set", "Erinnerung an Trainingstagen um %d:00 Uhr."),
                    Map.entry("reminder_off", "Erinnerung ausgeschaltet."),
                    Map.entry("reminder_usage", "Schick /reminder mit einer Stunde von 0 bis 23, z. B. /reminder 18, oder /reminder off."),
                    Map.entry("stopped", "Telegram ist von deinem BeBetter-Konto getrennt. Du kannst es jederzeit in der App neu verbinden."),
                    Map.entry("unknown", "Das habe ich nicht verstanden. /help zeigt, was ich kann."),
                    Map.entry("photo_wait", "Ich schaue mir dein Foto an…"),
                    Map.entry("photo_result", "%s\n≈ %d kcal · Eiweiß %d g · Kohlenhydrate %d g · Fett %d g\n(Schätzung durch KI, Sicherheit: %s)\n\nIns heutige Ernährungstagebuch eintragen?"),
                    Map.entry("btn_save", "✅ Eintragen"),
                    Map.entry("btn_drop", "✖ Verwerfen"),
                    Map.entry("saved", "Ins Ernährungstagebuch eingetragen."),
                    Map.entry("dropped", "Verworfen."),
                    Map.entry("expired", "Diese Schätzung ist abgelaufen. Bitte schick das Foto noch einmal."),
                    Map.entry("photo_error", "Das hat leider nicht geklappt: %s"),
                    Map.entry("error", "Da ist etwas schiefgelaufen. Bitte versuch es später noch einmal."),
                    Map.entry("private_only", "Bitte schreib mir in einem privaten Chat."),
                    Map.entry("cmd_today", "Heutiges Training"),
                    Map.entry("cmd_week", "Diese Woche"),
                    Map.entry("cmd_reminder", "Tägliche Erinnerung, z. B. /reminder 18"),
                    Map.entry("cmd_help", "Was ich kann"),
                    Map.entry("cmd_stop", "Telegram trennen")),
            "ru", Map.ofEntries(
                    Map.entry("not_linked", "Привет! Я бот BeBetter. Чтобы подключить аккаунт, открой приложение: Профиль → Настройки → Telegram → Подключить.\n%s"),
                    Map.entry("linked", "Готово, твой аккаунт BeBetter подключён. В дни тренировок я напомню тебе в %d:00.\n\nПришли фото еды, и я оценю калории.\n\n/today – тренировка сегодня\n/week – эта неделя\n/reminder 7 – напоминание в 7:00, /reminder off\n/stop – отключить"),
                    Map.entry("code_invalid", "Эта ссылка устарела или уже использована. Создай новую в приложении (Настройки → Telegram)."),
                    Map.entry("help", "/today – тренировка сегодня\n/week – эта неделя\n/reminder 18 – напоминание в 18:00 (/reminder off)\n/stop – отключить Telegram\n\nПришли фото еды, чтобы оценить калории."),
                    Map.entry("no_plan", "На эту неделю ещё нет плана тренировок. Создай его в приложении:\n%s"),
                    Map.entry("rest_day", "Сегодня тренировки нет. Хорошего отдыха!"),
                    Map.entry("today", "Сегодня: %s (%s)\n\n%s\n\nВноси подходы в приложении: %s"),
                    Map.entry("week", "Эта неделя: выполнено %d из %d тренировок\n\n%s"),
                    Map.entry("status_DONE", "выполнено"),
                    Map.entry("status_PARTIAL", "частично"),
                    Map.entry("status_IN_PROGRESS", "начато"),
                    Map.entry("status_OPEN", "открыто"),
                    Map.entry("conf_low", "низкая"),
                    Map.entry("conf_medium", "средняя"),
                    Map.entry("conf_high", "высокая"),
                    Map.entry("status_FAILED", "пропущено"),
                    Map.entry("reminder", "Время тренироваться! Сегодня %s, упражнений: %d.\n/today покажет детали."),
                    Map.entry("reminder_set", "Напоминание в дни тренировок в %d:00."),
                    Map.entry("reminder_off", "Напоминание выключено."),
                    Map.entry("reminder_usage", "Отправь /reminder с часом от 0 до 23, например /reminder 18, или /reminder off."),
                    Map.entry("stopped", "Telegram отключён от твоего аккаунта BeBetter. Подключить снова можно в приложении."),
                    Map.entry("unknown", "Не понял. /help покажет, что я умею."),
                    Map.entry("photo_wait", "Смотрю на фото…"),
                    Map.entry("photo_result", "%s\n≈ %d ккал · белки %d г · углеводы %d г · жиры %d г\n(Оценка ИИ, уверенность: %s)\n\nДобавить в дневник питания за сегодня?"),
                    Map.entry("btn_save", "✅ Добавить"),
                    Map.entry("btn_drop", "✖ Отменить"),
                    Map.entry("saved", "Добавлено в дневник питания."),
                    Map.entry("dropped", "Отменено."),
                    Map.entry("expired", "Эта оценка устарела. Пришли фото ещё раз."),
                    Map.entry("photo_error", "Не получилось: %s"),
                    Map.entry("error", "Что-то пошло не так. Попробуй позже."),
                    Map.entry("private_only", "Пожалуйста, напиши мне в личном чате."),
                    Map.entry("cmd_today", "Тренировка сегодня"),
                    Map.entry("cmd_week", "Эта неделя"),
                    Map.entry("cmd_reminder", "Напоминание, например /reminder 18"),
                    Map.entry("cmd_help", "Что я умею"),
                    Map.entry("cmd_stop", "Отключить Telegram")),
            "uk", Map.ofEntries(
                    Map.entry("not_linked", "Привіт! Я бот BeBetter. Щоб підключити акаунт, відкрий застосунок: Профіль → Налаштування → Telegram → Підключити.\n%s"),
                    Map.entry("linked", "Готово, твій акаунт BeBetter підключено. У дні тренувань я нагадаю тобі о %d:00.\n\nНадішли фото їжі, і я оціню калорії.\n\n/today – тренування сьогодні\n/week – цей тиждень\n/reminder 7 – нагадування о 7:00, /reminder off\n/stop – відключити"),
                    Map.entry("code_invalid", "Це посилання застаріло або вже використане. Створи нове в застосунку (Налаштування → Telegram)."),
                    Map.entry("help", "/today – тренування сьогодні\n/week – цей тиждень\n/reminder 18 – нагадування о 18:00 (/reminder off)\n/stop – відключити Telegram\n\nНадішли фото їжі, щоб оцінити калорії."),
                    Map.entry("no_plan", "На цей тиждень ще немає плану тренувань. Створи його в застосунку:\n%s"),
                    Map.entry("rest_day", "Сьогодні тренування немає. Гарного відпочинку!"),
                    Map.entry("today", "Сьогодні: %s (%s)\n\n%s\n\nВнось підходи в застосунку: %s"),
                    Map.entry("week", "Цей тиждень: виконано %d з %d тренувань\n\n%s"),
                    Map.entry("status_DONE", "виконано"),
                    Map.entry("status_PARTIAL", "частково"),
                    Map.entry("status_IN_PROGRESS", "розпочато"),
                    Map.entry("status_OPEN", "відкрито"),
                    Map.entry("conf_low", "низька"),
                    Map.entry("conf_medium", "середня"),
                    Map.entry("conf_high", "висока"),
                    Map.entry("status_FAILED", "пропущено"),
                    Map.entry("reminder", "Час тренуватися! Сьогодні %s, вправ: %d.\n/today покаже деталі."),
                    Map.entry("reminder_set", "Нагадування в дні тренувань о %d:00."),
                    Map.entry("reminder_off", "Нагадування вимкнено."),
                    Map.entry("reminder_usage", "Надішли /reminder з годиною від 0 до 23, наприклад /reminder 18, або /reminder off."),
                    Map.entry("stopped", "Telegram відключено від твого акаунта BeBetter. Підключити знову можна в застосунку."),
                    Map.entry("unknown", "Не зрозумів. /help покаже, що я вмію."),
                    Map.entry("photo_wait", "Дивлюся на фото…"),
                    Map.entry("photo_result", "%s\n≈ %d ккал · білки %d г · вуглеводи %d г · жири %d г\n(Оцінка ШІ, впевненість: %s)\n\nДодати до щоденника харчування за сьогодні?"),
                    Map.entry("btn_save", "✅ Додати"),
                    Map.entry("btn_drop", "✖ Скасувати"),
                    Map.entry("saved", "Додано до щоденника харчування."),
                    Map.entry("dropped", "Скасовано."),
                    Map.entry("expired", "Ця оцінка застаріла. Надішли фото ще раз."),
                    Map.entry("photo_error", "Не вийшло: %s"),
                    Map.entry("error", "Щось пішло не так. Спробуй пізніше."),
                    Map.entry("private_only", "Будь ласка, напиши мені в особистому чаті."),
                    Map.entry("cmd_today", "Тренування сьогодні"),
                    Map.entry("cmd_week", "Цей тиждень"),
                    Map.entry("cmd_reminder", "Нагадування, наприклад /reminder 18"),
                    Map.entry("cmd_help", "Що я вмію"),
                    Map.entry("cmd_stop", "Відключити Telegram")));
}
