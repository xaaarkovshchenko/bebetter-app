package de.bebetter.backend.telegram;

import java.util.List;

import de.bebetter.backend.web.ApiException;
import java.time.OffsetDateTime;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Telegram in den Einstellungen: Status, Verbinden-Link, Erinnerungszeit, Trennen. */
@RestController
public class TelegramController {

    /** enabled: Bot auf dem Server eingerichtet. reminderHour null = Erinnerung aus. */
    public record Status(boolean enabled, String botUsername, boolean connected, Integer reminderHour,
                         OffsetDateTime connectedAt) {}

    public record LinkResponse(String url, long expiresInMinutes) {}

    public record ReminderRequest(Integer hour) {}

    private final TelegramLinks links;
    private final TelegramProperties props;
    private final TelegramApi api;

    public TelegramController(TelegramLinks links, TelegramProperties props, TelegramApi api) {
        this.links = links;
        this.props = props;
        this.api = api;
    }

    private static long id(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }

    @GetMapping("/account/telegram")
    public Status status(@AuthenticationPrincipal Jwt jwt) {
        var link = links.byUser(id(jwt));
        return new Status(props.enabled(), props.enabled() ? props.username() : null, link.isPresent(),
                link.map(TelegramLinks.Link::reminderHour).orElse(null),
                link.map(TelegramLinks.Link::connectedAt).orElse(null));
    }

    @PostMapping("/account/telegram/link")
    public LinkResponse link(@AuthenticationPrincipal Jwt jwt) {
        if (!props.enabled()) throw new ApiException("Telegram is not set up on this server.");
        String code = links.newCode(id(jwt));
        return new LinkResponse("https://t.me/" + props.username() + "?start=" + code,
                TelegramLinks.CODE_VALIDITY.toMinutes());
    }

    @PutMapping("/account/telegram/reminder")
    public Status reminder(@AuthenticationPrincipal Jwt jwt, @RequestBody(required = false) ReminderRequest body) {
        Integer hour = body == null ? null : body.hour();
        if (hour != null && (hour < 0 || hour > 23)) throw new ApiException("Please choose an hour from 0 to 23.");
        if (!links.setReminder(id(jwt), hour)) throw new ApiException("Telegram is not connected.");
        return status(jwt);
    }

    @DeleteMapping("/account/telegram")
    public Map<String, String> unlink(@AuthenticationPrincipal Jwt jwt) {
        links.unlinkUser(id(jwt)).ifPresent(link -> {
            if (!props.enabled()) return;
            try {
                api.send(link.chatId(), TelegramTexts.get(link.language(), "stopped"), List.of());
            } catch (RuntimeException e) {
                TelegramBot.logFailure("goodbye", e, props.botToken());
            }
        });
        return Map.of("message", "Telegram disconnected.");
    }
}
