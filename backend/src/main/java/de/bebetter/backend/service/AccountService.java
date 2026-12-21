package de.bebetter.backend.service;

import de.bebetter.backend.domain.User;
import de.bebetter.backend.dto.AccountRequests;
import de.bebetter.backend.dto.AccountResponse;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.validation.PasswordPolicy;
import de.bebetter.backend.validation.RegistrationRules;
import de.bebetter.backend.web.ApiException;
import de.bebetter.backend.web.InvalidInputException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Konto, Einstellungen, Avatar, Datenexport und Löschen für die Profil- und Settings-Seite. */
@Service
public class AccountService {

    /** Gezeichnete Avatare der App (frontend/src/components/Avatar.jsx). */
    public static final Set<String> PRESETS =
            Set.of("flame", "dumbbell", "bolt", "mountain", "leaf", "heart", "kettlebell", "runner");
    /** Das Bild wird im Browser auf 256 × 256 verkleinert; mehr wird nicht angenommen. */
    /** Designs der App; weitere kommen später dazu (frontend/src/utils/themes.js). */
    public static final Set<String> DESIGNS = Set.of("night-lime", "liquid-glass", "white-neon", "white-glass");
    /** Sprachen der App (frontend/src/i18n). */
    public static final Set<String> LANGUAGES = Set.of("en", "de", "ru", "uk");
    static final int MAX_IMAGE_BYTES = 150 * 1024;

    private final UserRepository users;
    private final ProfileRepository profiles;
    private final PasswordEncoder passwords;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final de.bebetter.backend.security.AttemptLimiter limiter;
    private final de.bebetter.backend.security.AttemptLimits limits;

    public AccountService(UserRepository users, ProfileRepository profiles, PasswordEncoder passwords,
                          JdbcTemplate jdbc, Clock clock,
                          de.bebetter.backend.security.AttemptLimiter limiter,
                          de.bebetter.backend.security.AttemptLimits limits) {
        this.users = users;
        this.profiles = profiles;
        this.passwords = passwords;
        this.jdbc = jdbc;
        this.clock = clock;
        this.limiter = limiter;
        this.limits = limits;
    }

    private boolean isSubAdmin(Long userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from admin_berechtigung where nutzer_id = ?)", Boolean.class, userId));
    }

    private User user(Long userId) {
        return users.findById(userId).orElseThrow(() -> new ApiException("User not found."));
    }

    private void requirePassword(User user, String password, String field) {
        String value = password == null ? "" : password;
        if (value.isEmpty())
            throw new InvalidInputException(Map.of(field, "Please enter your current password."));
        // Gegen Passwort-Raten mit einem gestohlenen Token (falsche Versuche je Nutzer begrenzen)
        String failures = "password-fail:" + user.getId();
        var window = de.bebetter.backend.security.AttemptLimits.FAILURE_WINDOW;
        limiter.check(failures, limits.passwordFailuresPerUser(), window);
        if (PasswordPolicy.exceedsByteLimit(value) || !passwords.matches(value, user.getPasswordHash())) {
            limiter.record(failures, window);
            throw new InvalidInputException(Map.of(field, "The password is wrong."));
        }
        limiter.reset(failures);
    }

    @Transactional(readOnly = true)
    public AccountResponse load(Long userId) {
        User u = user(userId);
        var rows = jdbc.queryForList("""
                select avatar_vorlage, avatar_bild, avatar_mime, design, sprache from nutzer_einstellung
                where nutzer_id = ?""", userId);
        String preset = null;
        String image = null;
        String design = "liquid-glass";
        String language = null;
        if (!rows.isEmpty()) {
            var row = rows.get(0);
            language = (String) row.get("sprache");
            design = (String) row.get("design");
            preset = (String) row.get("avatar_vorlage");
            if (row.get("avatar_bild") instanceof byte[] bytes)
                image = "data:" + row.get("avatar_mime") + ";base64," + Base64.getEncoder().encodeToString(bytes);
        }
        return new AccountResponse(u.getName(), u.getEmail(), u.getRegisteredAt().toLocalDate(),
                preset, image, design, language, isSubAdmin(userId));
    }

    @Transactional
    public AccountResponse updateDetails(Long userId, AccountRequests.Details request) {
        if (request == null) throw new InvalidInputException(Map.of());
        User u = user(userId);
        Map<String, String> errors = new LinkedHashMap<>();
        String nameError = RegistrationRules.checkName(request.name());
        String emailError = RegistrationRules.checkEmail(request.email());
        if (nameError != null) errors.put("name", nameError);
        if (emailError != null) errors.put("email", emailError);
        if (!errors.isEmpty()) throw new InvalidInputException(errors);

        String email = RegistrationRules.normalizeEmail(request.email());
        if (!email.equalsIgnoreCase(u.getEmail())) {
            requirePassword(u, request.currentPassword(), "currentPassword");
            if (users.existsByEmailIgnoreCase(email))
                throw new InvalidInputException(Map.of("email", "This email address is already in use."));
            u.setEmail(email);
        }
        u.setName(request.name().trim());
        users.saveAndFlush(u);
        return load(userId);
    }

    @Transactional
    public User changePassword(Long userId, AccountRequests.Password request) {
        if (request == null) throw new InvalidInputException(Map.of());
        User u = user(userId);
        requirePassword(u, request.currentPassword(), "currentPassword");
        String error = RegistrationRules.checkPassword(request.newPassword());
        if (error != null) throw new InvalidInputException(Map.of("newPassword", error));
        u.setPasswordHash(passwords.encode(request.newPassword()));
        // Alle anderen Geräte abmelden (z. B. wenn das alte Passwort gestohlen wurde)
        u.revokeTokens();
        return users.saveAndFlush(u);
    }

    /** Prüft nur das Passwort (vor dem Löschen der Ernährungsdaten im anderen Dienst). */
    @Transactional(readOnly = true)
    public void checkPassword(Long userId, AccountRequests.Confirm request) {
        requirePassword(user(userId), request == null ? null : request.password(), "password");
    }

    @Transactional
    public AccountResponse updateSettings(Long userId, AccountRequests.Settings request) {
        if (request == null || (request.design() == null && request.language() == null))
            throw new InvalidInputException(Map.of());
        if (request.language() != null && !LANGUAGES.contains(request.language()))
            throw new InvalidInputException(Map.of("language", "This language is not available."));
        if (request.design() != null && !DESIGNS.contains(request.design()))
            throw new InvalidInputException(Map.of("design", "This design is not available yet."));
        user(userId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbc.update("insert into nutzer_einstellung (nutzer_id, aktualisiert_am) values (?, ?) on conflict do nothing",
                userId, now);
        jdbc.update("""
                update nutzer_einstellung set design = coalesce(?, design),
                    sprache = coalesce(?, sprache), aktualisiert_am = ? where nutzer_id = ?""",
                request.design(), request.language(), now, userId);
        return load(userId);
    }

    @Transactional
    public AccountResponse updateAvatar(Long userId, AccountRequests.Avatar request) {
        if (request == null) throw new InvalidInputException(Map.of());
        user(userId);
        String preset = request.preset();
        byte[] image = null;
        String mime = null;
        if (request.image() != null && !request.image().isBlank()) {
            String value = request.image();
            String prefix = value.startsWith("data:image/jpeg;base64,") ? "data:image/jpeg;base64,"
                    : value.startsWith("data:image/png;base64,") ? "data:image/png;base64," : null;
            if (prefix == null) throw new InvalidInputException(Map.of("image", "Please choose a JPG or PNG image."));
            try {
                image = Base64.getDecoder().decode(value.substring(prefix.length()));
            } catch (IllegalArgumentException e) {
                throw new InvalidInputException(Map.of("image", "The image could not be read."));
            }
            mime = prefix.substring(5, prefix.indexOf(';'));
            if (image.length == 0 || image.length > MAX_IMAGE_BYTES || !matches(image, mime))
                throw new InvalidInputException(Map.of("image", "The image could not be read or is too large."));
            preset = null;
        } else if (preset == null || !PRESETS.contains(preset)) {
            throw new InvalidInputException(Map.of("preset", "Please choose an avatar."));
        }
        jdbc.update("""
                insert into nutzer_einstellung (nutzer_id, avatar_vorlage, avatar_bild, avatar_mime, aktualisiert_am)
                values (?, ?, ?, ?, ?)
                on conflict (nutzer_id) do update set avatar_vorlage = excluded.avatar_vorlage,
                    avatar_bild = excluded.avatar_bild, avatar_mime = excluded.avatar_mime,
                    aktualisiert_am = excluded.aktualisiert_am""",
                userId, preset, image, mime, OffsetDateTime.now(clock));
        return load(userId);
    }

    /** Erkennt JPEG/PNG an den ersten Bytes, damit nur echte Bilder gespeichert werden. */
    static boolean matches(byte[] b, String mime) {
        if (mime.equals("image/jpeg")) return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8;
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    /** Alle Daten des Nutzers im Haupt-Backend (die Ernährungsdaten liefert der Ernährungsdienst). */
    @Transactional(readOnly = true)
    public Map<String, Object> export(Long userId) {
        Map<String, Object> out = new LinkedHashMap<>();
        AccountResponse account = load(userId);
        out.put("account", account);
        out.put("profile", jdbc.queryForList("""
                select alter_jahre, geschlecht, groesse_cm, gewicht_kg, ziel, fitnesslevel, ausstattung,
                       trainingstage, erstellt_am, aktualisiert_am from profil where nutzer_id = ?""", userId));
        out.put("plans", jdbc.queryForList("""
                select p.wochen_start, e.label as einheit, e.datum, u.position_nr, u.exercise_id, u.saetze,
                       u.wiederholungen, u.gewicht_kg
                from trainingsplan p join einheit e on e.plan_id = p.id join plan_uebung u on u.einheit_id = e.id
                where p.nutzer_id = ? order by p.wochen_start, e.position_nr, u.position_nr""", userId));
        out.put("results", jdbc.queryForList("""
                select trainingsdatum, uebung_id, gewicht_kg, wiederholungen, vorgabe_geschafft, erstellt_am
                from trainingsergebnis where nutzer_id = ? order by trainingsdatum, id""", userId));
        out.put("favorites", jdbc.queryForList(
                "select uebung_id, erstellt_am from lieblingsuebung where nutzer_id = ? order by erstellt_am", userId));
        out.put("goalWeight", jdbc.queryForList(
                "select zielgewicht_kg from nutzer_einstellung where nutzer_id = ?", userId));
        out.put("bodyWeight", jdbc.queryForList(
                "select datum, gewicht_kg from koerpergewicht where nutzer_id = ? order by datum", userId));
        out.put("progressPhotos", jdbc.queryForList(
                "select datum, bild from fortschrittsfoto where nutzer_id = ? order by datum", userId).stream()
                .map(row -> Map.of("date", row.get("datum"), "image",
                        "data:image/jpeg;base64," + Base64.getEncoder().encodeToString((byte[]) row.get("bild"))))
                .toList());
        out.put("consents", jdbc.queryForList(
                "select art, version, zugestimmt_am from nutzer_einwilligung where nutzer_id = ? order by art", userId));
        out.put("supportMessages", jdbc.queryForList(
                "select art, text, erstellt_am, erledigt_am from support_meldung where nutzer_id = ? order by erstellt_am", userId));
        out.put("telegram", jdbc.queryForList(
                "select chat_id, sprache, erinnerung_stunde, verbunden_am from telegram_verknuepfung where nutzer_id = ?",
                userId));
        return out;
    }

    /** Löscht das Konto nach Passwortprüfung; die Datenbank-Kaskade entfernt alle Trainingsdaten. */
    @Transactional
    public void delete(Long userId, AccountRequests.Confirm request) {
        profiles.findForPlan(userId);   // gleiche Profilsperre wie die Trainingsdienste
        User u = users.findForDelete(userId).orElseThrow(() -> new ApiException("User not found."));
        if (u.isAdmin()) throw new ApiException("Admin cannot be deleted.");
        requirePassword(u, request == null ? null : request.password(), "password");
        users.delete(u);
        users.flush();
    }

}
