package de.bebetter.nutrition.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.bebetter.nutrition.domain.Allergen;
import de.bebetter.nutrition.domain.DailyActivity;
import de.bebetter.nutrition.domain.Diet;
import de.bebetter.nutrition.domain.EntrySource;
import de.bebetter.nutrition.domain.Ingredient;
import de.bebetter.nutrition.domain.LogEntry;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.Meal;
import de.bebetter.nutrition.domain.MealSlot;
import de.bebetter.nutrition.domain.Plan;
import de.bebetter.nutrition.domain.Preferences;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

// Alle SQL-Zugriffe des Dienstes an einer Stelle
@Repository
public class NutritionStore {

    private static final TypeReference<List<Ingredient>> INGREDIENTS = new TypeReference<>() { };

    private final JdbcClient db;
    private final ObjectMapper json;

    public NutritionStore(JdbcClient db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    // --- Zustimmung zum KI-Hinweis ---

    public Optional<OffsetDateTime> consentAt(long userId, int version) {
        return db.sql("SELECT zugestimmt_am FROM ki_einwilligung WHERE nutzer_id = ? AND version >= ?")
                .params(userId, version).query(OffsetDateTime.class).optional();
    }

    public void saveConsent(long userId, int version, OffsetDateTime at) {
        db.sql("""
                INSERT INTO ki_einwilligung (nutzer_id, version, zugestimmt_am) VALUES (?, ?, ?)
                ON CONFLICT (nutzer_id) DO UPDATE SET version = EXCLUDED.version, zugestimmt_am = EXCLUDED.zugestimmt_am
                """).params(userId, version, at).update();
    }

    /** Zustimmung zurücknehmen: KI-Funktionen sind danach gesperrt, bis der Nutzer erneut zustimmt. */
    public void withdrawConsent(long userId) {
        db.sql("DELETE FROM ki_einwilligung WHERE nutzer_id = ?").param(userId).update();
    }

    // --- Konto: Export und Löschen ---

    /** Alle gespeicherten Daten des Nutzers als einfache Zeilen (Vorschaubilder als Base64). */
    public java.util.Map<String, Object> export(long userId) {
        var out = new java.util.LinkedHashMap<String, Object>();
        out.put("consent", db.sql("SELECT version, zugestimmt_am FROM ki_einwilligung WHERE nutzer_id = ?")
                .param(userId).query().listOfRows());
        out.put("preferences", db.sql("""
                SELECT ernaehrungsform, unvertraeglichkeiten, abneigungen, mahlzeiten_pro_tag, alltagsaktivitaet,
                       aktualisiert_am FROM ernaehrungsprofil WHERE nutzer_id = ?""").param(userId).query().listOfRows());
        out.put("plans", db.sql("""
                SELECT p.datum, p.kcal_ziel, p.protein_g, p.kohlenhydrate_g, p.fett_g, m.slot, m.name, m.zutaten,
                       m.zubereitung, m.kcal, m.protein_g AS mahlzeit_protein_g,
                       m.kohlenhydrate_g AS mahlzeit_kohlenhydrate_g, m.fett_g AS mahlzeit_fett_g
                FROM ernaehrungsplan p LEFT JOIN plan_mahlzeit m ON m.plan_id = p.id
                WHERE p.nutzer_id = ? ORDER BY p.datum, p.id, m.position""").param(userId).query().listOfRows());
        out.put("diary", db.sql("""
                SELECT datum, quelle, beschreibung, kcal, protein_g, kohlenhydrate_g, fett_g, ki_sicherheit,
                       erstellt_am, mahlzeit, vorschau FROM mahlzeit_eintrag WHERE nutzer_id = ? ORDER BY datum, id""")
                .param(userId).query().listOfRows().stream().map(row -> {
                    var r = new java.util.LinkedHashMap<String, Object>(row);
                    Object img = r.remove("vorschau");
                    r.put("preview", img instanceof byte[] b
                            ? "data:image/jpeg;base64," + java.util.Base64.getEncoder().encodeToString(b) : null);
                    return r;
                }).toList());
        out.put("water", db.sql("SELECT datum, glaeser FROM wasser WHERE nutzer_id = ? ORDER BY datum")
                .param(userId).query().listOfRows());
        return out;
    }

    /** Entfernt alle Daten des Nutzers (Konto löschen). Mahlzeiten der Pläne gehen per Kaskade mit. */
    public void deleteUser(long userId) {
        for (String table : List.of("ki_einwilligung", "ernaehrungsprofil", "ernaehrungsplan",
                "mahlzeit_eintrag", "ki_nutzung", "wasser"))
            db.sql("DELETE FROM " + table + " WHERE nutzer_id = ?").param(userId).update();
    }

    // --- Vorlieben ---

    public Optional<Preferences> preferences(long userId) {
        return db.sql("SELECT * FROM ernaehrungsprofil WHERE nutzer_id = ?").param(userId)
                .query((rs, n) -> new Preferences(
                        Diet.fromCode(rs.getString("ernaehrungsform")),
                        allergies(rs.getString("unvertraeglichkeiten")),
                        rs.getString("abneigungen"),
                        rs.getInt("mahlzeiten_pro_tag"),
                        DailyActivity.fromCode(rs.getString("alltagsaktivitaet"))))
                .optional();
    }

    public void savePreferences(long userId, Preferences p, OffsetDateTime at) {
        String allergies = p.allergies().stream().map(Allergen::code).sorted().collect(Collectors.joining(","));
        db.sql("""
                INSERT INTO ernaehrungsprofil (nutzer_id, ernaehrungsform, unvertraeglichkeiten, abneigungen,
                                               mahlzeiten_pro_tag, alltagsaktivitaet, aktualisiert_am)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (nutzer_id) DO UPDATE SET ernaehrungsform = EXCLUDED.ernaehrungsform,
                    unvertraeglichkeiten = EXCLUDED.unvertraeglichkeiten, abneigungen = EXCLUDED.abneigungen,
                    mahlzeiten_pro_tag = EXCLUDED.mahlzeiten_pro_tag, alltagsaktivitaet = EXCLUDED.alltagsaktivitaet,
                    aktualisiert_am = EXCLUDED.aktualisiert_am
                """).params(userId, p.diet().code(), allergies, p.dislikes(), p.mealsPerDay(),
                p.dailyActivity().code(), at).update();
    }

    private static Set<Allergen> allergies(String csv) {
        Set<Allergen> set = EnumSet.noneOf(Allergen.class);
        if (csv == null || csv.isBlank()) return set;
        Arrays.stream(csv.split(",")).map(Allergen::fromCode).forEach(set::add);
        return set;
    }

    // --- Tageslimits ---

    /** Zählt eine KI-Anfrage, wenn das Limit noch nicht erreicht ist (atomar). */
    public boolean tryUse(long userId, LocalDate day, String kind, int limit) {
        if (limit <= 0) return false;
        return db.sql("""
                INSERT INTO ki_nutzung (nutzer_id, datum, art, anzahl) VALUES (?, ?, ?, 1)
                ON CONFLICT (nutzer_id, datum, art) DO UPDATE SET anzahl = ki_nutzung.anzahl + 1
                WHERE ki_nutzung.anzahl < ?
                RETURNING anzahl
                """).params(userId, day, kind, limit).query(Integer.class).optional().isPresent();
    }

    /** Pseudo-Nutzer-ID der Zeile, die alle KI-Anfragen eines Tages zusammen zählt. */
    static final long ALL_USERS = 0;
    static final String ALL_KINDS = "all";

    /** Zählt eine KI-Anfrage im gemeinsamen Tageslimit aller Nutzer (atomar). */
    public boolean tryUseGlobal(LocalDate day, int limit) {
        return tryUse(ALL_USERS, day, ALL_KINDS, limit);
    }

    public int used(long userId, LocalDate day, String kind) {
        return db.sql("SELECT anzahl FROM ki_nutzung WHERE nutzer_id = ? AND datum = ? AND art = ?")
                .params(userId, day, kind).query(Integer.class).optional().orElse(0);
    }

    /** Kennzahlen für das Admin-Dashboard (nur Zahlen, keine Nutzerdaten). */
    public record AdminCounts(int aiUsed, int plansToday, int photosToday, long meals, long mealsToday,
                              long usersWithMeals, java.util.Map<LocalDate, Integer> aiPerDay) {}

    public AdminCounts adminCounts(LocalDate day, int days) {
        int plans = db.sql("SELECT COALESCE(SUM(anzahl),0) FROM ki_nutzung WHERE datum = ? AND art = 'plan' AND nutzer_id <> ?")
                .params(day, ALL_USERS).query(Integer.class).single();
        int photos = db.sql("SELECT COALESCE(SUM(anzahl),0) FROM ki_nutzung WHERE datum = ? AND art = 'photo' AND nutzer_id <> ?")
                .params(day, ALL_USERS).query(Integer.class).single();
        long meals = db.sql("SELECT count(*) FROM mahlzeit_eintrag").query(Long.class).single();
        long today = db.sql("SELECT count(*) FROM mahlzeit_eintrag WHERE datum = ?").params(day).query(Long.class).single();
        long users = db.sql("SELECT count(DISTINCT nutzer_id) FROM mahlzeit_eintrag").query(Long.class).single();
        java.util.Map<LocalDate, Integer> perDay = new java.util.TreeMap<>();
        db.sql("SELECT datum, anzahl FROM ki_nutzung WHERE nutzer_id = ? AND art = ? AND datum > ?")
                .params(ALL_USERS, ALL_KINDS, day.minusDays(days))
                .query((rs, i) -> perDay.put(rs.getObject(1, LocalDate.class), rs.getInt(2))).list();
        return new AdminCounts(used(ALL_USERS, day, ALL_KINDS), plans, photos, meals, today, users, perDay);
    }

    // --- Pläne ---

    public int plansOn(long userId, LocalDate day) {
        return db.sql("SELECT count(*) FROM ernaehrungsplan WHERE nutzer_id = ? AND datum = ?")
                .params(userId, day).query(Integer.class).single();
    }

    public long savePlan(long userId, LocalDate day, Macros targets, String model, List<Meal> meals,
                         OffsetDateTime at) {
        long planId = db.sql("""
                INSERT INTO ernaehrungsplan (nutzer_id, datum, kcal_ziel, protein_g, kohlenhydrate_g, fett_g,
                                             modell, erstellt_am)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """).params(userId, day, targets.kcal(), targets.proteinG(), targets.carbsG(), targets.fatG(),
                model, at).query(Long.class).single();
        int position = 0;
        for (Meal meal : meals) {
            db.sql("""
                    INSERT INTO plan_mahlzeit (plan_id, position, slot, name, zutaten, zubereitung, kcal, protein_g,
                                               kohlenhydrate_g, fett_g, bild_url, bild_fotograf, bild_quelle,
                                               bild_lizenz, bild_lizenz_url)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """).params(planId, position++, meal.slot().code(), meal.name(), write(meal.ingredients()),
                    meal.preparation(), meal.macros().kcal(), meal.macros().proteinG(), meal.macros().carbsG(),
                    meal.macros().fatG(), meal.image() == null ? null : meal.image().url(),
                    meal.image() == null ? null : meal.image().photographer(),
                    meal.image() == null ? null : meal.image().sourceUrl(),
                    meal.image() == null ? null : meal.image().license(),
                    meal.image() == null ? null : meal.image().licenseUrl()).update();
        }
        return planId;
    }

    public Optional<Plan> latestPlan(long userId, LocalDate day) {
        return db.sql("SELECT * FROM ernaehrungsplan WHERE nutzer_id = ? AND datum = ? ORDER BY id DESC LIMIT 1")
                .params(userId, day).query((rs, n) -> plan(rs)).optional();
    }

    public Optional<Meal> meal(long userId, long planId, long mealId) {
        return db.sql("""
                SELECT m.* FROM plan_mahlzeit m JOIN ernaehrungsplan p ON p.id = m.plan_id
                WHERE m.id = ? AND p.id = ? AND p.nutzer_id = ?
                """).params(mealId, planId, userId).query((rs, n) -> meal(rs)).optional();
    }

    private Plan plan(ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        List<Meal> meals = db.sql("SELECT * FROM plan_mahlzeit WHERE plan_id = ? ORDER BY position")
                .param(id).query((r, n) -> meal(r)).list();
        Macros total = meals.stream().map(Meal::macros).reduce(Macros.ZERO, Macros::plus);
        return new Plan(id, rs.getObject("datum", LocalDate.class),
                new Macros(rs.getInt("kcal_ziel"), rs.getInt("protein_g"), rs.getInt("kohlenhydrate_g"),
                        rs.getInt("fett_g")),
                total, rs.getString("modell"), meals);
    }

    private Meal meal(ResultSet rs) throws SQLException {
        return new Meal(rs.getLong("id"), MealSlot.fromCode(rs.getString("slot")), rs.getString("name"),
                read(rs.getString("zutaten")), rs.getString("zubereitung"),
                new Macros(rs.getInt("kcal"), rs.getInt("protein_g"), rs.getInt("kohlenhydrate_g"),
                        rs.getInt("fett_g")),
                rs.getString("bild_url") == null ? null : new de.bebetter.nutrition.domain.MealImage(
                        rs.getString("bild_url"), rs.getString("bild_fotograf"), rs.getString("bild_quelle"),
                        rs.getString("bild_lizenz"), rs.getString("bild_lizenz_url")));
    }

    // --- Tagebuch ---

    public long addEntry(long userId, LocalDate day, EntrySource source, String description, Macros m,
                         String confidence, OffsetDateTime at, byte[] thumbnail, String imageUrl, MealSlot slot) {
        return db.sql("""
                INSERT INTO mahlzeit_eintrag (nutzer_id, datum, quelle, beschreibung, kcal, protein_g,
                                              kohlenhydrate_g, fett_g, ki_sicherheit, erstellt_am, vorschau, bild_url,
                                              mahlzeit)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """).params(userId, day, source.code(), description, m.kcal(), m.proteinG(), m.carbsG(),
                m.fatG(), confidence, at, thumbnail, imageUrl, slot == null ? null : slot.code())
                .query(Long.class).single();
    }

    /** Gläser Wasser an einem Tag (0, wenn nichts eingetragen). */
    public int water(long userId, LocalDate day) {
        return db.sql("SELECT glaeser FROM wasser WHERE nutzer_id = ? AND datum = ?").params(userId, day)
                .query(Integer.class).optional().orElse(0);
    }

    public void setWater(long userId, LocalDate day, int glasses) {
        db.sql("""
                INSERT INTO wasser (nutzer_id, datum, glaeser) VALUES (?, ?, ?)
                ON CONFLICT (nutzer_id, datum) DO UPDATE SET glaeser = EXCLUDED.glaeser""")
                .params(userId, day, glasses).update();
    }

    /** Zuletzt gegessen: je Beschreibung der neueste Eintrag, neueste zuerst. */
    public List<LogEntry> recent(long userId, int limit) {
        return db.sql("""
                SELECT * FROM (
                    SELECT DISTINCT ON (beschreibung) * FROM mahlzeit_eintrag WHERE nutzer_id = ?
                    ORDER BY beschreibung, erstellt_am DESC, id DESC) latest
                ORDER BY erstellt_am DESC, id DESC LIMIT ?""")
                .params(userId, limit).query(NutritionStore::entry).list();
    }

    private static LogEntry entry(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        String slot = rs.getString("mahlzeit");
        return new LogEntry(rs.getLong("id"), rs.getObject("datum", LocalDate.class),
                EntrySource.fromCode(rs.getString("quelle")), rs.getString("beschreibung"),
                new Macros(rs.getInt("kcal"), rs.getInt("protein_g"), rs.getInt("kohlenhydrate_g"),
                        rs.getInt("fett_g")),
                rs.getString("ki_sicherheit"), image(rs.getBytes("vorschau"), rs.getString("bild_url")),
                slot == null ? null : MealSlot.fromCode(slot), rs.getObject("erstellt_am", OffsetDateTime.class));
    }

    static String image(byte[] thumbnail, String imageUrl) {
        if (thumbnail != null && thumbnail.length > 0)
            return "data:image/jpeg;base64," + java.util.Base64.getEncoder().encodeToString(thumbnail);
        return imageUrl;
    }

    /** Summen je Tag von from bis to (nur Tage mit Einträgen). */
    public java.util.Map<LocalDate, Macros> dailyTotals(long userId, LocalDate from, LocalDate to) {
        java.util.Map<LocalDate, Macros> totals = new java.util.TreeMap<>();
        db.sql("""
                SELECT datum, SUM(kcal) AS kcal, SUM(protein_g) AS p, SUM(kohlenhydrate_g) AS k, SUM(fett_g) AS f
                FROM mahlzeit_eintrag WHERE nutzer_id = ? AND datum BETWEEN ? AND ? GROUP BY datum""")
                .params(userId, from, to)
                .query((rs, n) -> totals.put(rs.getObject("datum", LocalDate.class),
                        new Macros(rs.getInt("kcal"), rs.getInt("p"), rs.getInt("k"), rs.getInt("f"))))
                .list();
        return totals;
    }

    public List<LogEntry> entries(long userId, LocalDate day) {
        return db.sql("SELECT * FROM mahlzeit_eintrag WHERE nutzer_id = ? AND datum = ? ORDER BY erstellt_am, id")
                .params(userId, day)
                .query(NutritionStore::entry).list();
    }

    public boolean deleteEntry(long userId, long entryId) {
        return db.sql("DELETE FROM mahlzeit_eintrag WHERE id = ? AND nutzer_id = ?")
                .params(entryId, userId).update() > 0;
    }

    private String write(List<Ingredient> ingredients) {
        try {
            return json.writeValueAsString(ingredients);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private List<Ingredient> read(String text) {
        try {
            return json.readValue(text, INGREDIENTS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
