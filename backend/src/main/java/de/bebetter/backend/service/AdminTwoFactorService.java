package de.bebetter.backend.service;

import de.bebetter.backend.security.AttemptLimiter;
import de.bebetter.backend.security.TotpService;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Zwei-Faktor-Anmeldung für den Adminbereich (Haupt-Admin und Sub-Admins).
 * Das Geheimnis liegt verschlüsselt in der Datenbank (Schlüssel aus JWT_SECRET), Wiederherstellungscodes nur als Hash.
 */
@Service
public class AdminTwoFactorService {

    static final Duration WINDOW = Duration.ofMinutes(15);
    static final int MAX_WRONG = 5;
    private static final String CODE_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";

    private final JdbcTemplate jdbc;
    private final TotpService totp;
    private final AttemptLimiter limiter;
    private final SecretKeySpec key;
    private final boolean enabled;
    private final SecureRandom random = new SecureRandom();

    public AdminTwoFactorService(JdbcTemplate jdbc, TotpService totp, AttemptLimiter limiter,
                                 @Value("${JWT_SECRET}") String secret,
                                 @Value("${admin.two-factor.enabled:true}") boolean enabled) throws GeneralSecurityException {
        this.jdbc = jdbc;
        this.totp = totp;
        this.limiter = limiter;
        this.enabled = enabled;
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(("admin-2fa|" + secret).getBytes(StandardCharsets.UTF_8));
        this.key = new SecretKeySpec(digest, "AES");
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean enrolled(long userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from admin_2fa where nutzer_id = ?)", Boolean.class, userId));
    }

    public Set<Long> enrolledIds() {
        return Set.copyOf(jdbc.queryForList("select nutzer_id from admin_2fa", Long.class));
    }

    public String newSecret() {
        return totp.newSecret();
    }

    public String uri(String account, String secret) {
        return totp.uri(account, secret);
    }

    public String qr(String uri) {
        return totp.qrSvg(uri);
    }

    /** Schließt die Einrichtung ab, wenn der Code zum neuen Geheimnis passt. Gibt die Wiederherstellungscodes zurück, sonst null. */
    @Transactional
    public List<String> confirm(long userId, String secret, String code) {
        String lock = lockKey(userId);
        limiter.check(lock, MAX_WRONG, WINDOW);
        long step = totp.verify(secret, code, 0);
        if (step < 0) {
            limiter.record(lock, WINDOW);
            return null;
        }
        jdbc.update("delete from admin_2fa where nutzer_id = ?", userId);
        jdbc.update("delete from admin_2fa_recovery where nutzer_id = ?", userId);
        jdbc.update("insert into admin_2fa (nutzer_id, secret_enc, last_step) values (?, ?, ?)", userId, encrypt(secret), step);
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String plain = randomCode();
            codes.add(plain.substring(0, 5) + "-" + plain.substring(5));
            jdbc.update("insert into admin_2fa_recovery (nutzer_id, code_hash) values (?, ?)", userId, hash(plain));
        }
        return codes;
    }

    /** Prüft Authenticator-Code oder (einmalig) einen Wiederherstellungscode. Wirft 429 nach zu vielen Fehlversuchen. */
    @Transactional
    public boolean verify(long userId, String input) {
        String lock = lockKey(userId);
        limiter.check(lock, MAX_WRONG, WINDOW);
        boolean ok = check(userId, input == null ? "" : input);
        if (!ok) limiter.record(lock, WINDOW);
        return ok;
    }

    private boolean check(long userId, String input) {
        var rows = jdbc.queryForList("select secret_enc, last_step from admin_2fa where nutzer_id = ?", userId);
        if (rows.isEmpty()) return false;
        String clean = input.replaceAll("[\\s-]", "").toLowerCase();
        if (clean.matches("\\d{6}")) {
            long step = totp.verify(decrypt((String) rows.get(0).get("secret_enc")), clean,
                    ((Number) rows.get(0).get("last_step")).longValue());
            // bedingtes Update: derselbe Code lässt sich kein zweites Mal verwenden
            return step >= 0 && jdbc.update("update admin_2fa set last_step = ? where nutzer_id = ? and last_step < ?",
                    step, userId, step) == 1;
        }
        if (clean.length() != 10) return false;
        return jdbc.update("update admin_2fa_recovery set benutzt_am = now() where nutzer_id = ? and code_hash = ? and benutzt_am is null",
                userId, hash(clean)) == 1;
    }

    /** Entfernt die Einrichtung (Gerät verloren, oder Sub-Admin wurde entfernt). Beim nächsten Login wird neu eingerichtet. */
    @Transactional
    public void reset(long userId) {
        jdbc.update("delete from admin_2fa where nutzer_id = ?", userId);
        jdbc.update("delete from admin_2fa_recovery where nutzer_id = ?", userId);
    }

    private static String lockKey(long userId) {
        return "admin-2fa:" + userId;
    }

    private String randomCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        return sb.toString();
    }

    private static String hash(String plain) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(plain.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String encrypt(String plain) {
        try {
            byte[] iv = new byte[12];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] all = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, all, 0, iv.length);
            System.arraycopy(encrypted, 0, all, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(all);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String decrypt(String stored) {
        try {
            byte[] all = Base64.getDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, all, 0, 12));
            return new String(cipher.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
