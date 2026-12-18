package de.bebetter.backend.telegram;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Holt neue Nachrichten per Long Polling (getUpdates). Dafür braucht der Server keine öffentliche
 * Webhook-Adresse; es darf aber nur EINE Backend-Instanz mit demselben Token laufen.
 */
@Component
public class TelegramPoller implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(TelegramPoller.class);
    static final int POLL_SECONDS = 25;

    private final TelegramApi api;
    private final TelegramBot bot;
    private final TelegramProperties props;
    private volatile boolean running;
    private Thread thread;

    public TelegramPoller(TelegramApi api, TelegramBot bot, TelegramProperties props) {
        this.api = api;
        this.bot = bot;
        this.props = props;
    }

    @Override
    public void start() {
        if (!props.pollingEnabled()) {
            log.info("Telegram bot is off (TELEGRAM_BOT_TOKEN / TELEGRAM_BOT_USERNAME not set)");
            return;
        }
        running = true;
        thread = Thread.ofVirtual().name("telegram-poller").start(this::loop);
        log.info("Telegram bot @{} started", props.username());
    }

    private void loop() {
        registerCommands();
        long offset = 0;
        while (running) {
            try {
                List<TelegramUpdate> updates = api.updates(offset, POLL_SECONDS);
                for (TelegramUpdate update : updates) {
                    offset = update.updateId() + 1;
                    try {
                        bot.handle(update);
                    } catch (RuntimeException e) {
                        TelegramBot.logFailure("update", e, props.botToken());
                        try {
                            api.send(update.chatId(), TelegramTexts.get(TelegramTexts.language(update.languageCode()), "error"), List.of());
                        } catch (RuntimeException ignored) {
                            // Telegram selbst nicht erreichbar
                        }
                    }
                }
            } catch (RuntimeException e) {
                if (!running) return;
                TelegramBot.logFailure("getUpdates", e, props.botToken());
                sleep(5_000);
            }
        }
    }

    private void registerCommands() {
        try {
            api.setCommands(TelegramTexts.commands("en"), null);
            for (String lang : TelegramTexts.LANGUAGES) api.setCommands(TelegramTexts.commands(lang), lang);
        } catch (RuntimeException e) {
            TelegramBot.logFailure("setMyCommands", e, props.botToken());
        }
        String url = props.webAppUrl();
        if (url != null) {
            try {
                api.setMenuButton("BeBetter", url);
            } catch (RuntimeException e) {
                TelegramBot.logFailure("setChatMenuButton", e, props.botToken());
            }
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void stop() {
        running = false;
        if (thread != null) thread.interrupt();
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
