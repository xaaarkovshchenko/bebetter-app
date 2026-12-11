package de.bebetter.backend.service;

import de.bebetter.backend.domain.User;
import de.bebetter.backend.repository.UserRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * Fachliches „heute“ eines Nutzers: echte Zeit plus Simulationsversatz.
 * Ohne Simulation (Versatz 0) identisch mit {@link TimeProvider#today()}.
 */
@Component
public class UserTime {

    private final TimeProvider time;
    private final UserRepository users;

    public UserTime(TimeProvider time, UserRepository users) {
        this.time = time;
        this.users = users;
    }

    public LocalDate today(Long userId) {
        int offset = users.findById(userId).map(User::getTimeOffsetDays).orElse(0);
        return time.today().plusDays(offset);
    }

    /** Simulierende Nutzer dürfen alle Einheiten der aktuellen (simulierten) Woche bearbeiten. */
    public boolean simulating(Long userId) {
        return users.findById(userId).map(User::isCanSimulate).orElse(false);
    }
}
