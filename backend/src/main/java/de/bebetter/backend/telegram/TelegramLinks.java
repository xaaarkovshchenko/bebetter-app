package de.bebetter.backend.telegram;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Verknüpfung Konto ↔ Telegram-Chat und die Einmal-Codes dafür (Tabellen aus V27). */
@Component
public class TelegramLinks {

    public static final Duration CODE_VALIDITY = Duration.ofMinutes(15);
    public static final int DEFAULT_REMINDER_HOUR = 18;

    public record Link(long userId, long chatId, String language, Integer reminderHour,
                       LocalDate lastReminder, OffsetDateTime connectedAt) {}

    /**
     * language: die im Konto gewählte Sprache (nutzer_einstellung.sprache, gleich in App und Bot);
     * ohne Wahl die zuletzt von Telegram gemeldete Sprache des Chats.
     */
    private static final RowMapper<Link> ROW = (rs, i) -> new Link(rs.getLong("nutzer_id"), rs.getLong("chat_id"),
            rs.getString("sprache_wirksam"), (Integer) rs.getObject("erinnerung_stunde", Integer.class),
            rs.getObject("letzte_erinnerung", LocalDate.class), rs.getObject("verbunden_am", OffsetDateTime.class));

    private static final String SELECT = """
            select tv.*, coalesce(ne.sprache, tv.sprache) as sprache_wirksam from telegram_verknuepfung tv
            left join nutzer_einstellung ne on ne.nutzer_id = tv.nutzer_id
            """;

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public TelegramLinks(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Neuer Einmal-Code; ältere Codes desselben Nutzers werden ungültig. */
    @Transactional
    public String newCode(long userId) {
        jdbc.update("delete from telegram_code where nutzer_id = ? or gueltig_bis < ?", userId, now());
        byte[] bytes = new byte[18];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);   // 24 Zeichen [A-Za-z0-9_-]
        jdbc.update("insert into telegram_code (code_hash, nutzer_id, gueltig_bis) values (?, ?, ?)",
                hash(code), userId, now().plus(CODE_VALIDITY));
        return code;
    }

    /**
     * Löst einen Code ein und verknüpft den Chat mit dem Konto. Eine frühere Verknüpfung des Kontos
     * oder des Chats wird ersetzt. Leer, wenn der Code unbekannt oder abgelaufen ist.
     */
    @Transactional
    public Optional<Long> redeem(String code, long chatId, String language) {
        if (code == null || code.isBlank() || code.length() > 64) return Optional.empty();
        List<Long> users = jdbc.queryForList(
                "delete from telegram_code where code_hash = ? and gueltig_bis >= ? returning nutzer_id",
                Long.class, hash(code), now());
        if (users.isEmpty()) return Optional.empty();
        long userId = users.get(0);
        jdbc.update("delete from telegram_verknuepfung where nutzer_id = ? or chat_id = ?", userId, chatId);
        jdbc.update("""
                insert into telegram_verknuepfung (nutzer_id, chat_id, sprache, erinnerung_stunde, verbunden_am)
                values (?, ?, ?, ?, ?)""", userId, chatId, language, DEFAULT_REMINDER_HOUR, now());
        return Optional.of(userId);
    }

    public Optional<Link> byChat(long chatId) {
        return jdbc.query(SELECT + "where tv.chat_id = ?", ROW, chatId).stream().findFirst();
    }

    public Optional<Link> byUser(long userId) {
        return jdbc.query(SELECT + "where tv.nutzer_id = ?", ROW, userId).stream().findFirst();
    }

    /** Trennt die Verknüpfung; liefert den bisherigen Chat (für eine Abschiedsnachricht). */
    public Optional<Link> unlinkUser(long userId) {
        Optional<Link> link = byUser(userId);
        jdbc.update("delete from telegram_verknuepfung where nutzer_id = ?", userId);
        jdbc.update("delete from telegram_code where nutzer_id = ?", userId);
        return link;
    }

    public void unlinkChat(long chatId) {
        jdbc.update("delete from telegram_verknuepfung where chat_id = ?", chatId);
    }

    /** hour null = Erinnerung aus. */
    public boolean setReminder(long userId, Integer hour) {
        return jdbc.update("update telegram_verknuepfung set erinnerung_stunde = ? where nutzer_id = ?",
                hour, userId) > 0;
    }

    /** Im Konto gewählte Sprache (Settings der App oder /language im Bot); leer, wenn noch keine gewählt. */
    public Optional<String> accountLanguage(long userId) {
        return jdbc.queryForList("select sprache from nutzer_einstellung where nutzer_id = ?", String.class, userId)
                .stream().filter(java.util.Objects::nonNull).findFirst();
    }

    /** Sprache im Konto speichern: gilt dann für den Bot und für die App auf jedem Gerät. */
    @Transactional
    public void setAccountLanguage(long userId, String language) {
        jdbc.update("insert into nutzer_einstellung (nutzer_id, aktualisiert_am) values (?, ?) on conflict do nothing",
                userId, now());
        jdbc.update("update nutzer_einstellung set sprache = ?, aktualisiert_am = ? where nutzer_id = ?",
                language, now(), userId);
    }

    /** Von Telegram gemeldete Sprache des Chats (gilt, solange im Konto keine gewählt ist). */
    public void setLanguage(long chatId, String language) {
        jdbc.update("update telegram_verknuepfung set sprache = ? where chat_id = ? and sprache <> ?",
                language, chatId, language);
    }

    /** Verknüpfungen, deren Erinnerung zu dieser Stunde fällig ist und heute noch nicht kam. */
    public List<Link> dueReminders(int hour, LocalDate today) {
        return jdbc.query(SELECT + "where tv.erinnerung_stunde = ? and (tv.letzte_erinnerung is null or tv.letzte_erinnerung < ?)",
                ROW, hour, today);
    }

    /** Alle Verknüpfungen, bei denen Erinnerungen nicht ausgeschaltet sind (bekommen auch den Wochenbericht). */
    public List<Link> reportRecipients() {
        return jdbc.query(SELECT + "where tv.erinnerung_stunde is not null", ROW);
    }

    public void markReminded(long userId, LocalDate day) {
        jdbc.update("update telegram_verknuepfung set letzte_erinnerung = ? where nutzer_id = ?", day, userId);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    static String hash(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
