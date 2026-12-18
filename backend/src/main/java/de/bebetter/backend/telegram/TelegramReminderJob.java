package de.bebetter.backend.telegram;

import java.util.List;

import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Jede volle Stunde (Europe/Berlin): Nutzer mit Erinnerung zu dieser Stunde bekommen eine Nachricht,
 * wenn heute ein offenes Training ansteht. Höchstens eine Erinnerung pro Tag.
 */
@Component
public class TelegramReminderJob {

    private final TelegramLinks links;
    private final TelegramBot bot;
    private final TelegramApi api;
    private final TelegramProperties props;
    private final Clock clock;

    public TelegramReminderJob(TelegramLinks links, TelegramBot bot, TelegramApi api,
                               TelegramProperties props, Clock clock) {
        this.links = links;
        this.bot = bot;
        this.api = api;
        this.props = props;
        this.clock = clock;
    }

    @Scheduled(cron = "${telegram.reminder-cron:0 0 * * * *}", zone = "Europe/Berlin")
    public void run() {
        if (props.enabled()) remind(LocalDateTime.now(clock));
    }

    /** Sonntag 19:00 (Europe/Berlin): Wochenbericht an alle mit eingeschalteter Erinnerung. */
    @Scheduled(cron = "${telegram.report-cron:0 0 19 * * SUN}", zone = "Europe/Berlin")
    public void weeklyReport() {
        if (!props.enabled()) return;
        for (TelegramLinks.Link link : links.reportRecipients()) {
            try {
                api.send(link.chatId(), bot.weeklyReport(link.userId(), link.language()), List.of());
            } catch (RuntimeException e) {
                TelegramBot.logFailure("weekly report", e, props.botToken());
            }
        }
    }

    public void remind(LocalDateTime now) {
        for (TelegramLinks.Link link : links.dueReminders(now.getHour(), now.toLocalDate())) {
            links.markReminded(link.userId(), now.toLocalDate());
            try {
                bot.reminderText(link.userId(), link.language()).ifPresent(text -> api.send(link.chatId(), text, List.of()));
            } catch (RuntimeException e) {
                TelegramBot.logFailure("reminder", e, props.botToken());
            }
        }
    }
}
