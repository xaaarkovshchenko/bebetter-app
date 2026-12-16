package de.bebetter.backend.service;

import java.time.OffsetDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Speichert die Zustimmungen der Registrierung (und nachgeholte Zustimmungen nach dem Login) als Nachweis (Art. 7 Abs. 1 DSGVO), Tabelle nutzer_einwilligung.
 * VERSION erhöhen, wenn sich Nutzungsbedingungen, Datenschutzerklärung oder der Einwilligungstext wesentlich ändern
 * (Frontend: frontend/src/legal/operator.js, LEGAL_VERSION).
 */
@Component
public class LegalConsents {

    public static final int VERSION = 1;
    public static final String TERMS_PRIVACY = "NUTZUNG_DATENSCHUTZ";
    public static final String HEALTH_DATA = "GESUNDHEITSDATEN";

    private final JdbcTemplate jdbc;

    public LegalConsents(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** true, wenn beide Zustimmungen in der aktuellen Fassung vorliegen. */
    public boolean isCurrent(long userId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from nutzer_einwilligung where nutzer_id = ? and version >= ?",
                Integer.class, userId, VERSION);
        return n != null && n >= 2;
    }

    public void recordRegistration(long userId, OffsetDateTime at) {
        for (String art : new String[] {TERMS_PRIVACY, HEALTH_DATA}) {
            jdbc.update("""
                    insert into nutzer_einwilligung (nutzer_id, art, version, zugestimmt_am) values (?, ?, ?, ?)
                    on conflict (nutzer_id, art) do update set version = excluded.version,
                        zugestimmt_am = excluded.zugestimmt_am""", userId, art, VERSION, at);
        }
    }
}
