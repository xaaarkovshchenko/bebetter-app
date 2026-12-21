package de.bebetter.backend.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Kennzahlen für das Admin-Dashboard. Aktiv = hat in dem Zeitraum eine Übung von Hand als geschafft markiert. */
@Service
public class DashboardService {

    public static final int CHART_DAYS = 14;

    public record Day(LocalDate date, long count) {}

    public record Dashboard(long users, long suspended, long newSevenDays, long newThirtyDays,
                            long activeSevenDays, long activeThirtyDays, long sessionsToday,
                            List<Day> sessionsPerDay, long maxSessions) {}

    private final JdbcTemplate jdbc;
    private final TimeProvider time;

    public DashboardService(JdbcTemplate jdbc, TimeProvider time) {
        this.jdbc = jdbc;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard() {
        LocalDate today = time.today();
        long users = count("select count(*) from nutzer where rolle = 'USER'");
        long suspended = count("select count(*) from nutzer where gesperrt_am is not null");
        long new7 = count("select count(*) from nutzer where rolle = 'USER' and registriert_am >= ?::date", today.minusDays(6));
        long new30 = count("select count(*) from nutzer where rolle = 'USER' and registriert_am >= ?::date", today.minusDays(29));
        long active7 = active(today.minusDays(6));
        long active30 = active(today.minusDays(29));

        Map<LocalDate, Long> perDay = new HashMap<>();
        jdbc.query("""
                select m.datum, count(distinct e.id) from markierung m
                join plan_uebung pu on pu.id = m.plan_uebung_id
                join einheit e on e.id = pu.einheit_id
                where m.automatisch = false and m.geschafft = true and m.datum >= ?
                group by m.datum""", rs -> {
            perDay.put(rs.getObject(1, LocalDate.class), rs.getLong(2));
        }, today.minusDays(CHART_DAYS - 1));
        List<Day> days = new ArrayList<>();
        long max = 0;
        for (int i = CHART_DAYS - 1; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            long c = perDay.getOrDefault(d, 0L);
            max = Math.max(max, c);
            days.add(new Day(d, c));
        }
        return new Dashboard(users, suspended, new7, new30, active7, active30,
                perDay.getOrDefault(today, 0L), days, max);
    }

    private long active(LocalDate since) {
        return count("""
                select count(distinct p.nutzer_id) from markierung m
                join plan_uebung pu on pu.id = m.plan_uebung_id
                join einheit e on e.id = pu.einheit_id
                join trainingsplan p on p.id = e.plan_id
                where m.automatisch = false and m.geschafft = true and m.datum >= ?""", since);
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }
}
