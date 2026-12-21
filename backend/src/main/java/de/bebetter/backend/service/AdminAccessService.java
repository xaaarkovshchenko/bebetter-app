package de.bebetter.backend.service;

import de.bebetter.backend.domain.User;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.validation.RegistrationRules;
import de.bebetter.backend.web.ApiException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sub-Admins (normale Konten mit zusätzlichem Zugang zum Adminbereich) und das Aktionsprotokoll.
 * Nur der Haupt-Admin (Rolle ADMIN) ernennt oder entfernt Sub-Admins.
 */
@Service
public class AdminAccessService {

    /** Aktionen im Protokoll (Schlüssel für die Übersetzung: log.action.<KEY>). */
    public static final String LOGIN = "LOGIN";
    public static final String USER_DELETED = "USER_DELETED";
    public static final String SIMULATION_ON = "SIMULATION_ON";
    public static final String SIMULATION_OFF = "SIMULATION_OFF";
    public static final String SUBADMIN_ADDED = "SUBADMIN_ADDED";
    public static final String SUBADMIN_REMOVED = "SUBADMIN_REMOVED";
    public static final String USER_SUSPENDED = "USER_SUSPENDED";
    public static final String USER_UNSUSPENDED = "USER_UNSUSPENDED";
    public static final String USER_LOGOUT_ALL = "USER_LOGOUT_ALL";
    public static final String TWOFA_ENABLED = "TWOFA_ENABLED";
    public static final String TWOFA_RESET = "TWOFA_RESET";
    public static final String SUPPORT_DONE = "SUPPORT_DONE";
    public static final String SUPPORT_REOPENED = "SUPPORT_REOPENED";
    public static final String CATALOG_CREATED = "CATALOG_CREATED";
    public static final String CATALOG_UPDATED = "CATALOG_UPDATED";
    public static final String CATALOG_HIDDEN = "CATALOG_HIDDEN";
    public static final String CATALOG_SHOWN = "CATALOG_SHOWN";

    public record SubAdmin(Long userId, String name, String email, LocalDateTime grantedAt) {}

    /** targetName ist null, wenn das Ziel-Konto nicht mehr existiert. */
    public record LogEntry(LocalDateTime time, String actor, String action, Long targetId, String targetName,
                           String targetText) {}

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final Clock clock;

    public AdminAccessService(JdbcTemplate jdbc, UserRepository users, Clock clock) {
        this.jdbc = jdbc;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public boolean isSubAdmin(Long userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from admin_berechtigung where nutzer_id = ?)", Boolean.class, userId));
    }

    @Transactional(readOnly = true)
    public Set<Long> subAdminIds() {
        return jdbc.queryForList("select nutzer_id from admin_berechtigung", Long.class)
                .stream().collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public List<SubAdmin> subAdmins() {
        return jdbc.query("""
                select u.id, u.name, u.email, b.erteilt_am from admin_berechtigung b
                join nutzer u on u.id = b.nutzer_id order by b.erteilt_am desc, u.id desc""",
                (rs, i) -> new SubAdmin(rs.getLong(1), rs.getString(2), rs.getString(3),
                        berlin(rs.getObject(4, OffsetDateTime.class))));
    }

    /** Macht ein bestehendes Konto (Rolle USER) zum Sub-Admin. */
    @Transactional
    public void add(User actor, String email) {
        String normalized = RegistrationRules.normalizeEmail(email);
        User target = users.findByEmailIgnoreCase(normalized)
                .orElseThrow(() -> new ApiException("error.noAccount"));
        if (target.isAdmin()) throw new ApiException("error.isAdmin");
        if (isSubAdmin(target.getId())) throw new ApiException("error.alreadySub");
        jdbc.update("insert into admin_berechtigung (nutzer_id, erteilt_von, erteilt_am) values (?, ?, ?)",
                target.getId(), actor.getId(), OffsetDateTime.now(clock));
        log(actor, SUBADMIN_ADDED, target.getId());
    }

    @Transactional
    public void remove(User actor, Long userId) {
        if (jdbc.update("delete from admin_berechtigung where nutzer_id = ?", userId) == 0)
            throw new ApiException("error.notSub");
        log(actor, SUBADMIN_REMOVED, userId);
    }

    @Transactional
    public void log(User actor, String action, Long targetId) {
        jdbc.update("""
                insert into admin_protokoll (zeitpunkt, akteur_id, akteur_name, aktion, ziel_id)
                values (?, ?, ?, ?, ?)""",
                OffsetDateTime.now(clock), actor.getId(), actor.getName(), action, targetId);
    }

    /** Protokollzeile mit einem Text als Ziel (z. B. Übungs-ID), wenn das Ziel kein Konto ist. */
    @Transactional
    public void logText(User actor, String action, String targetText) {
        jdbc.update("""
                insert into admin_protokoll (zeitpunkt, akteur_id, akteur_name, aktion, ziel_text)
                values (?, ?, ?, ?, ?)""",
                OffsetDateTime.now(clock), actor.getId(), actor.getName(), action, targetText);
    }

    @Transactional(readOnly = true)
    public List<LogEntry> recent(int limit) {
        return jdbc.query("""
                select p.zeitpunkt, p.akteur_name, p.aktion, p.ziel_id, u.name, p.ziel_text from admin_protokoll p
                left join nutzer u on u.id = p.ziel_id order by p.zeitpunkt desc, p.id desc limit ?""",
                (rs, i) -> new LogEntry(berlin(rs.getObject(1, OffsetDateTime.class)), rs.getString(2),
                        rs.getString(3), (Long) rs.getObject(4), rs.getString(5), rs.getString(6)), limit);
    }

    private static LocalDateTime berlin(OffsetDateTime time) {
        return time.atZoneSameInstant(BERLIN).toLocalDateTime();
    }
}
