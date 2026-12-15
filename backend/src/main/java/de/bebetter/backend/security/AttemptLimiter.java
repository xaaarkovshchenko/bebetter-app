package de.bebetter.backend.security;

import de.bebetter.backend.web.TooManyRequestsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Zählt Versuche je Schlüssel (z. B. "login-ip:1.2.3.4") in einem gleitenden Zeitfenster.
 * Schützt Login, Registrierung und Passwortprüfungen vor automatischem Durchprobieren.
 * Bekannte Grenze: liegt im Speicher dieses Prozesses (wie die TokenBlocklist); nach einem
 * Neustart beginnen die Zähler neu, mehrere Instanzen zählen getrennt.
 */
@Component
public class AttemptLimiter {

    /** Ab so vielen Schlüsseln werden abgelaufene Einträge aufgeräumt (Speicher bleibt begrenzt). */
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final Map<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    public AttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    /** Zählt einen Versuch; wirft 429, wenn im Fenster schon {@code limit} Versuche gezählt sind. */
    public void acquire(String key, int limit, Duration window) {
        check(key, limit, window);
        record(key, window);
    }

    /** Wirft 429, wenn im Fenster schon {@code limit} Versuche gezählt sind (zählt selbst nicht). */
    public void check(String key, int limit, Duration window) {
        Instant now = Instant.now(clock);
        Deque<Instant> list = attempts.get(key);
        if (list == null) return;
        synchronized (list) {
            prune(list, now, window);
            if (list.size() >= limit) {
                Instant oldest = list.peekFirst();
                long wait = Duration.between(now, oldest.plus(window)).toSeconds() + 1;
                throw new TooManyRequestsException(wait);
            }
        }
    }

    /** Zählt einen (z. B. fehlgeschlagenen) Versuch. */
    public void record(String key, Duration window) {
        Instant now = Instant.now(clock);
        if (attempts.size() > CLEANUP_THRESHOLD) cleanup(now, window);
        Deque<Instant> list = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (list) {
            prune(list, now, window);
            list.addLast(now);
        }
    }

    /** Vergisst alle Versuche (z. B. nach erfolgreichem Login). */
    public void reset(String key) {
        attempts.remove(key);
    }

    private static void prune(Deque<Instant> list, Instant now, Duration window) {
        while (!list.isEmpty() && !list.peekFirst().plus(window).isAfter(now)) list.pollFirst();
    }

    private void cleanup(Instant now, Duration window) {
        // Längstes genutztes Fenster ist 1 Stunde; ältere Einträge sind sicher abgelaufen
        Duration keep = window.compareTo(Duration.ofHours(1)) > 0 ? window : Duration.ofHours(1);
        attempts.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                prune(e.getValue(), now, keep);
                return e.getValue().isEmpty();
            }
        });
    }
}
