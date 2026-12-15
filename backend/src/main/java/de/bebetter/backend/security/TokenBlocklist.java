package de.bebetter.backend.security;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
//KI-Log Nr. 11
// Gesperrte Token-IDs nach Logout, bis zu ihrem Ablauf.
// Liegt in der Datenbank (Tabelle token_sperre): gilt auch nach einem Neustart und für mehrere Instanzen.
@Component
public class TokenBlocklist {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public TokenBlocklist(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void block(String tokenId, Instant expiresAt) {
        removeExpired();
        if (tokenId != null && expiresAt != null) {
            jdbc.update("""
                    insert into token_sperre (token_id, ablauf) values (?, ?)
                    on conflict (token_id) do nothing""",
                    tokenId, OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
        }
    }

    public boolean isBlocked(String tokenId) {
        return tokenId != null && Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists (select 1 from token_sperre where token_id = ?)", Boolean.class, tokenId));
    }

    private void removeExpired() {
        jdbc.update("delete from token_sperre where ablauf < ?",
                OffsetDateTime.ofInstant(Instant.now(clock), ZoneOffset.UTC));
    }
}
