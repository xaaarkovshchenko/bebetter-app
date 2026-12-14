package de.bebetter.backend.service;

import de.bebetter.backend.dto.BodyResponses;
import de.bebetter.backend.web.ApiException;
import de.bebetter.backend.web.InvalidInputException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Körpergewicht-Verlauf und Fortschrittsfotos. Je Tag ein Eintrag; Fotos nur für den eigenen Nutzer.
 * Ein Gewichtseintrag für heute setzt auch das Profilgewicht (Kalorienziel sofort aktuell). Eine
 * Neuplanung löst er bewusst nicht aus: sonst würde jedes Wiegen den nächsten Wochenplan neu erzeugen.
 */
@Service
public class BodyService {

    static final BigDecimal MIN = BigDecimal.valueOf(30);
    static final BigDecimal MAX = BigDecimal.valueOf(250);
    static final int MAX_IMAGE_BYTES = 450 * 1024;
    static final int MAX_THUMB_BYTES = 60 * 1024;
    private static final String JPEG = "data:image/jpeg;base64,";

    private final JdbcTemplate jdbc;
    private final de.bebetter.backend.repository.ProfileRepository profiles;
    private final UserTime time;
    private final Clock clock;

    public BodyService(JdbcTemplate jdbc, de.bebetter.backend.repository.ProfileRepository profiles,
                       UserTime time, Clock clock) {
        this.jdbc = jdbc;
        this.profiles = profiles;
        this.time = time;
        this.clock = clock;
    }

    private static BigDecimal checked(BigDecimal value, String field) {
        if (value == null || value.compareTo(MIN) < 0 || value.compareTo(MAX) > 0)
            throw new InvalidInputException(Map.of(field, "Please enter 30 to 250 kg."));
        return value.setScale(1, RoundingMode.HALF_UP);
    }

    @Transactional(readOnly = true)
    public BodyResponses.Weights weights(Long userId) {
        var entries = jdbc.query("""
                select datum, gewicht_kg from koerpergewicht where nutzer_id = ? order by datum""",
                (rs, i) -> new BodyResponses.Weight(rs.getDate(1).toLocalDate(), rs.getBigDecimal(2)), userId);
        var goal = jdbc.queryForList("select zielgewicht_kg from nutzer_einstellung where nutzer_id = ?",
                BigDecimal.class, userId);
        var trainingGoal = jdbc.queryForList("select ziel from profil where nutzer_id = ?", String.class, userId);
        return new BodyResponses.Weights(time.today(userId), entries, goal.isEmpty() ? null : goal.get(0),
                trainingGoal.isEmpty() ? null : trainingGoal.get(0).toLowerCase());
    }

    /** Gewicht für heute eintragen (ersetzt einen Eintrag von heute) und ins Profil übernehmen. */
    @Transactional
    public BodyResponses.Weights logWeight(Long userId, BodyResponses.WeightRequest request) {
        BigDecimal kg = checked(request == null ? null : request.weight(), "weight");
        LocalDate today = time.today(userId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        jdbc.update("""
                insert into koerpergewicht (nutzer_id, datum, gewicht_kg, erstellt_am) values (?, ?, ?, ?)
                on conflict (nutzer_id, datum) do update set gewicht_kg = excluded.gewicht_kg,
                    erstellt_am = excluded.erstellt_am""", userId, today, kg, now);
        profiles.findById(userId).ifPresent(p -> {
            p.setWeightKg(kg);
            p.setUpdatedAt(now);
            profiles.saveAndFlush(p);
        });
        return weights(userId);
    }

    @Transactional
    public BodyResponses.Weights deleteWeight(Long userId, LocalDate date) {
        if (jdbc.update("delete from koerpergewicht where nutzer_id = ? and datum = ?", userId, date) == 0)
            throw new ApiException("Entry not found.");
        return weights(userId);
    }

    @Transactional
    public BodyResponses.Weights setGoal(Long userId, BodyResponses.GoalRequest request) {
        BigDecimal goal = request == null || request.goalWeight() == null ? null
                : checked(request.goalWeight(), "goalWeight");
        jdbc.update("""
                insert into nutzer_einstellung (nutzer_id, zielgewicht_kg, aktualisiert_am) values (?, ?, ?)
                on conflict (nutzer_id) do update set zielgewicht_kg = excluded.zielgewicht_kg,
                    aktualisiert_am = excluded.aktualisiert_am""", userId, goal, OffsetDateTime.now(clock));
        return weights(userId);
    }

    private static String dataUrl(byte[] bytes) {
        return JPEG + Base64.getEncoder().encodeToString(bytes);
    }

    private static byte[] jpeg(String value, int max, String field) {
        byte[] b = null;
        if (value != null && value.startsWith(JPEG)) {
            try {
                b = Base64.getDecoder().decode(value.substring(JPEG.length()));
            } catch (IllegalArgumentException e) {
                b = null;
            }
        }
        if (b == null || b.length < 4 || b.length > max || (b[0] & 0xFF) != 0xFF || (b[1] & 0xFF) != 0xD8)
            throw new InvalidInputException(Map.of(field, "The photo could not be read or is too large."));
        return b;
    }

    @Transactional(readOnly = true)
    public BodyResponses.Photos photos(Long userId) {
        var list = jdbc.query("""
                select datum, vorschau from fortschrittsfoto where nutzer_id = ? order by datum desc""",
                (rs, i) -> new BodyResponses.Photo(rs.getDate(1).toLocalDate(), dataUrl(rs.getBytes(2))), userId);
        return new BodyResponses.Photos(time.today(userId), list);
    }

    @Transactional(readOnly = true)
    public BodyResponses.FullPhoto photo(Long userId, LocalDate date) {
        var list = jdbc.query("select bild from fortschrittsfoto where nutzer_id = ? and datum = ?",
                (rs, i) -> rs.getBytes(1), userId, date);
        if (list.isEmpty()) throw new ApiException("Photo not found.");
        return new BodyResponses.FullPhoto(date, dataUrl(list.get(0)));
    }

    /** Foto für heute speichern; ein Foto von heute wird ersetzt (das zuletzt gewählte bleibt). */
    @Transactional
    public BodyResponses.Photos savePhoto(Long userId, BodyResponses.PhotoRequest request) {
        if (request == null) throw new InvalidInputException(Map.of());
        byte[] image = jpeg(request.image(), MAX_IMAGE_BYTES, "image");
        byte[] thumb = jpeg(request.thumbnail(), MAX_THUMB_BYTES, "image");
        jdbc.update("""
                insert into fortschrittsfoto (nutzer_id, datum, bild, vorschau, erstellt_am) values (?, ?, ?, ?, ?)
                on conflict (nutzer_id, datum) do update set bild = excluded.bild, vorschau = excluded.vorschau,
                    erstellt_am = excluded.erstellt_am""",
                userId, time.today(userId), image, thumb, OffsetDateTime.now(clock));
        return photos(userId);
    }

    @Transactional
    public BodyResponses.Photos deletePhoto(Long userId, LocalDate date) {
        if (jdbc.update("delete from fortschrittsfoto where nutzer_id = ? and datum = ?", userId, date) == 0)
            throw new ApiException("Photo not found.");
        return photos(userId);
    }
}
