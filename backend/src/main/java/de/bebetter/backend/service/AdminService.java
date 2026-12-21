package de.bebetter.backend.service;

import de.bebetter.backend.domain.Role;
import de.bebetter.backend.domain.User;
import de.bebetter.backend.dto.AdminUserDetail;
import de.bebetter.backend.dto.AdminUserDto;
import de.bebetter.backend.dto.StatsResponse;
import de.bebetter.backend.dto.UserDeletedResponse;
import de.bebetter.backend.repository.ExerciseMarkRepository;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.repository.TrainingPlanRepository;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.web.ApiException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
// KI-Log Nr. 18
@Service
public class AdminService {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    private final UserRepository users;
    private final ProfileRepository profiles;
    private final TrainingPlanRepository plans;
    private final ExerciseMarkRepository marks;
    private final TimeProvider time;
    private final SimulationService simulation;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public AdminService(UserRepository users, ProfileRepository profiles,
                        TrainingPlanRepository plans, ExerciseMarkRepository marks,
                        TimeProvider time, SimulationService simulation,
                        JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.simulation = simulation;
        this.users = users;
        this.profiles = profiles;
        this.plans = plans;
        this.marks = marks;
        this.time = time;
    }

    private AdminUserDto dto(User u) {
        return new AdminUserDto(u.getId(), u.getName(), u.getEmail(),
                u.getRegisteredAt().atZoneSameInstant(BERLIN).toLocalDate(), u.getRole().name(),
                u.isCanSimulate(), u.isSuspended());
    }

    @Transactional(readOnly = true)
    public List<AdminUserDto> userList() {
        return users.findAllByOrderByRegisteredAtDesc().stream().map(this::dto).toList();
    }

    @Transactional(readOnly = true)
    public AdminUserDto user(Long id) {
        return users.findById(id).map(this::dto)
                .orElseThrow(() -> new ApiException("User not found."));
    }

    @Transactional(readOnly = true)
    public StatsResponse stats() {
        var today = time.today();
        return new StatsResponse(users.countByRole(Role.USER), plans.count(),
                marks.countByDateBetweenAndAutomaticFalse(today.minusDays(6), today));
    }

    /**
     * Berechtigung „Wochen simulieren“ setzen. Beim Entziehen werden simulierte Wochen
     * zurückgesetzt, damit der Nutzer wieder in der echten Woche trainiert.
     */
    @Transactional
    public AdminUserDto setSimulation(Long id, boolean enabled) {
        User u = users.findForDelete(id)
                .orElseThrow(() -> new ApiException("User not found."));
        if (u.isAdmin()) throw new ApiException("Admin cannot simulate weeks.");
        u.setCanSimulate(enabled);
        users.saveAndFlush(u);
        if (!enabled && u.getTimeOffsetDays() > 0) simulation.resetInternal(id);
        return dto(u);
    }

    @Transactional
    public UserDeletedResponse delete(Long id) {
        profiles.findForPlan(id);   // gleiche Profilsperre wie Trainingsdienste (falls Profil existiert)
        User u = users.findForDelete(id)
                .orElseThrow(() -> new ApiException("User not found."));
        if (u.isAdmin()) throw new ApiException("Admin cannot be deleted.");
        users.delete(u);            // Datenbank-Kaskade entfernt Profil, Pläne, Einheiten, Übungen, Markierungen
        users.flush();
        return new UserDeletedResponse("User deleted.", id);
    }

    /** Kennzahlen für die Detailseite (Level, Planwochen, Einheiten mit abgehakten Übungen, letztes Training). */
    @Transactional(readOnly = true)
    public AdminUserDetail details(Long id) {
        User u = users.findById(id).orElseThrow(() -> new ApiException("User not found."));
        String level = jdbc.query("select fitnesslevel from profil where nutzer_id = ?",
                (rs, i) -> rs.getString(1), id).stream().findFirst().orElse(null);
        long planWeeks = jdbc.queryForObject("select count(*) from trainingsplan where nutzer_id = ?",
                Long.class, id);
        // Eine Einheit zählt, sobald mindestens eine Übung von Hand als geschafft markiert wurde
        var done = jdbc.query("""
                select count(distinct e.id), max(m.datum) from markierung m
                join plan_uebung pu on pu.id = m.plan_uebung_id
                join einheit e on e.id = pu.einheit_id
                join trainingsplan p on p.id = e.plan_id
                where p.nutzer_id = ? and m.automatisch = false and m.geschafft = true""",
                (rs, i) -> new Object[] {rs.getLong(1), rs.getObject(2, LocalDate.class)}, id).get(0);
        return new AdminUserDetail(u.getId(), u.getName(), u.getEmail(),
                u.getRegisteredAt().atZoneSameInstant(BERLIN).toLocalDate(), u.getRole().name(),
                u.isCanSimulate(), u.isSuspended(), level, planWeeks, (Long) done[0], (LocalDate) done[1]);
    }

    /** Konto sperren oder entsperren. Beim Sperren: alle Tokens ungültig, Telegram getrennt. */
    @Transactional
    public AdminUserDto setSuspended(Long id, boolean suspended) {
        User u = users.findForDelete(id).orElseThrow(() -> new ApiException("User not found."));
        if (u.isAdmin()) throw new ApiException("error.adminSuspend");
        if (suspended) {
            u.suspend(OffsetDateTime.now(clock));
            jdbc.update("delete from telegram_verknuepfung where nutzer_id = ?", id);
            jdbc.update("delete from telegram_code where nutzer_id = ?", id);
        } else {
            u.unsuspend();
        }
        users.saveAndFlush(u);
        return dto(u);
    }

    /** Meldet das Konto auf allen Geräten ab (alle bisherigen Tokens werden ungültig). */
    @Transactional
    public void logoutEverywhere(Long id) {
        User u = users.findForDelete(id).orElseThrow(() -> new ApiException("User not found."));
        if (u.isAdmin()) throw new ApiException("error.adminLogout");
        u.revokeTokens();
        users.saveAndFlush(u);
    }
}
