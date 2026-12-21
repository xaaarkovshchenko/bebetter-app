package de.bebetter.backend.service;

import de.bebetter.backend.domain.User;
import de.bebetter.backend.web.ApiException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Support-Meldungen: Nutzer melden Probleme oder Wünsche, Admins bearbeiten sie. */
@Service
public class SupportService {

    public static final int MAX_LENGTH = 2000;
    public static final int MIN_LENGTH = 5;
    public static final int PER_DAY = 5;
    static final Set<String> TYPES = Set.of("PROBLEM", "WISH");
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    public record Ticket(long id, long userId, String userName, String type, String text, LocalDateTime created,
                         LocalDateTime done) {
        public boolean isDone() {
            return done != null;
        }
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final AdminAccessService access;

    public SupportService(JdbcTemplate jdbc, Clock clock, AdminAccessService access) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.access = access;
    }

    @Transactional
    public void submit(Long userId, String type, String message) {
        if (type == null || !TYPES.contains(type)) throw new ApiException("Please choose a type.");
        String text = message == null ? "" : message.trim();
        if (text.length() < MIN_LENGTH || text.length() > MAX_LENGTH)
            throw new ApiException("Please write 5 to 2000 characters.");
        OffsetDateTime now = OffsetDateTime.now(clock);
        Long recent = jdbc.queryForObject(
                "select count(*) from support_meldung where nutzer_id = ? and erstellt_am > ?", Long.class,
                userId, now.minusDays(1));
        if (recent != null && recent >= PER_DAY)
            throw new ApiException("You have sent too many messages today. Please try again tomorrow.");
        jdbc.update("insert into support_meldung (nutzer_id, art, text, erstellt_am) values (?, ?, ?, ?)",
                userId, type, text, now);
    }

    /** state: open (Standard), done oder all. Neueste zuerst. */
    @Transactional(readOnly = true)
    public List<Ticket> list(String state) {
        String where = "done".equals(state) ? "where s.erledigt_am is not null"
                : "all".equals(state) ? "" : "where s.erledigt_am is null";
        return jdbc.query("""
                select s.id, s.nutzer_id, u.name, s.art, s.text, s.erstellt_am, s.erledigt_am
                from support_meldung s join nutzer u on u.id = s.nutzer_id """ + " " + where
                + " order by s.erstellt_am desc, s.id desc limit 300",
                (rs, i) -> new Ticket(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        berlin(rs.getObject(6, OffsetDateTime.class)),
                        rs.getObject(7) == null ? null : berlin(rs.getObject(7, OffsetDateTime.class))));
    }

    @Transactional(readOnly = true)
    public long openCount() {
        Long n = jdbc.queryForObject("select count(*) from support_meldung where erledigt_am is null", Long.class);
        return n == null ? 0 : n;
    }

    @Transactional
    public void setDone(User actor, long id, boolean done) {
        int changed = jdbc.update("update support_meldung set erledigt_am = ? where id = ?",
                done ? OffsetDateTime.now(clock) : null, id);
        if (changed == 0) throw new ApiException("error.supportNotFound");
        access.logText(actor, done ? AdminAccessService.SUPPORT_DONE : AdminAccessService.SUPPORT_REOPENED, "#" + id);
    }

    private static LocalDateTime berlin(OffsetDateTime time) {
        return time.atZoneSameInstant(BERLIN).toLocalDateTime();
    }
}
