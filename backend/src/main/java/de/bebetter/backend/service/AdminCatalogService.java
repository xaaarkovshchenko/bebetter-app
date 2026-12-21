package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.domain.User;
import de.bebetter.backend.rules.WeekTemplate;
import de.bebetter.backend.web.ApiException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pflege des Übungskatalogs im Admin: Übungen ansehen, ändern, neu anlegen, aus- und einblenden.
 * Die Variantenketten (leichter/schwerer) werden hier nicht verändert, damit die Progression nicht
 * kaputtgeht. Ausgeblendete Übungen verschwinden aus neuen Plänen und dem Katalog, bestehende Pläne bleiben lesbar.
 */
@Service
public class AdminCatalogService {

    public static final List<String> GROUPS = WeekTemplate.MUSCLE_GROUPS;
    public static final List<String> EQUIPMENT = List.of("BARBELL", "DUMBBELL", "MACHINE", "CABLE", "KETTLEBELL", "BODYWEIGHT");
    public static final List<String> LOAD_TYPES = List.of("TOTAL", "PER_HAND", "BODYWEIGHT", "ASSISTED");
    public static final List<String> GOALS = List.of("MUSCLE_GAIN", "FAT_LOSS", "HEALTH");

    private static final Pattern SLUG = Pattern.compile("[^a-z0-9]+");

    /** Eingabe aus dem Formular. */
    public record Form(String name, String group, String equipment, String loadType, BigDecimal startFactor,
                       boolean advancedOnly, List<String> goals, String mediaSearch) {}

    public record Row(String id, String name, String group, String equipment, String loadType, boolean advancedOnly,
                      boolean active, long uses, String easierId, String harderId) {}

    public record Detail(Row row, BigDecimal startFactor, List<String> goals, String mediaSearch,
                         String easierName, String harderName) {}

    private final JdbcTemplate jdbc;
    private final ExerciseCatalog catalog;
    private final AdminAccessService access;

    public AdminCatalogService(JdbcTemplate jdbc, ExerciseCatalog catalog, AdminAccessService access) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<Row> list(String query, String group, String equipment, String state) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Row> rows = jdbc.query("""
                select u.id, u.name, u.muskelgruppe, u.ausstattung, u.lastart, u.nur_fortgeschritten, u.aktiv,
                       (select count(*) from plan_uebung p where p.exercise_id = u.id) as uses,
                       u.leichter_id, u.schwerer_id
                from uebung u""", (rs, i) -> new Row(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getBoolean(6), rs.getBoolean(7), rs.getLong(8), rs.getString(9), rs.getString(10)));
        return rows.stream()
                .filter(r -> q.isEmpty() || r.name().toLowerCase(Locale.ROOT).contains(q) || r.id().contains(q))
                .filter(r -> group == null || group.isBlank() || r.group().equals(group))
                .filter(r -> equipment == null || equipment.isBlank() || r.equipment().equals(equipment))
                .filter(r -> "hidden".equals(state) ? !r.active() : !"active".equals(state) || r.active())
                .sorted(Comparator.comparing(Row::group).thenComparing(Row::name))
                .toList();
    }

    @Transactional(readOnly = true)
    public Detail detail(String id) {
        var rows = jdbc.query("""
                select u.id, u.name, u.muskelgruppe, u.ausstattung, u.lastart, u.nur_fortgeschritten, u.aktiv,
                       (select count(*) from plan_uebung p where p.exercise_id = u.id),
                       u.leichter_id, u.schwerer_id, u.startfaktor, u.ziele, u.medien_suche
                from uebung u where u.id = ?""", (rs, i) -> {
            var row = new Row(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                    rs.getBoolean(6), rs.getBoolean(7), rs.getLong(8), rs.getString(9), rs.getString(10));
            return new Detail(row, rs.getBigDecimal(11), List.of(rs.getString(12).split(",")), rs.getString(13),
                    nameOf(row.easierId()), nameOf(row.harderId()));
        }, id);
        if (rows.isEmpty()) throw new ApiException("error.catalogNotFound");
        return rows.get(0);
    }

    private String nameOf(String id) {
        return id == null ? null : catalog.find(id).map(CatalogEntry::name).orElse(id);
    }

    @Transactional
    public String create(User actor, Form f) {
        validate(f);
        String id = slug(f.name());
        if (id.isEmpty()) throw new ApiException("error.catalogName");
        if (!jdbc.queryForList("select 1 from uebung where id = ?", id).isEmpty()) throw new ApiException("error.catalogExists");
        boolean bodyweight = "BODYWEIGHT".equals(f.loadType());
        jdbc.update("""
                insert into uebung (id, name, muskelgruppe, ausstattung, lastart, gewichtsstufen, startfaktor,
                                    nur_fortgeschritten, ziele, medien_suche, aktiv)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, true)""",
                id, f.name().trim(), f.group(), f.equipment(), f.loadType(), steps(f),
                bodyweight ? null : f.startFactor(), f.advancedOnly(), String.join(",", f.goals()), blankToNull(f.mediaSearch()));
        catalog.refresh();
        access.logText(actor, AdminAccessService.CATALOG_CREATED, id);
        return id;
    }

    @Transactional
    public void update(User actor, String id, Form f) {
        validate(f);
        Detail current = detail(id);
        boolean bodyweight = "BODYWEIGHT".equals(f.loadType());
        // Eine Übung in einer Variantenkette behält Gruppe, Gerät und Art der Last, sonst reißt die Kette
        if (current.row().easierId() != null || current.row().harderId() != null) {
            if (!current.row().loadType().equals(f.loadType()) || !current.row().equipment().equals(f.equipment())
                    || !current.row().group().equals(f.group()))
                throw new ApiException("error.catalogChain");
        }
        jdbc.update("""
                update uebung set name = ?, muskelgruppe = ?, ausstattung = ?, lastart = ?, gewichtsstufen = ?,
                       startfaktor = ?, nur_fortgeschritten = ?, ziele = ?, medien_suche = ? where id = ?""",
                f.name().trim(), f.group(), f.equipment(), f.loadType(), steps(f),
                bodyweight ? null : f.startFactor(), f.advancedOnly(), String.join(",", f.goals()),
                blankToNull(f.mediaSearch()), id);
        // Anderer Suchbegriff: gespeichertes GIF und Anleitung neu holen lassen
        if (!java.util.Objects.equals(blankToNull(f.mediaSearch()), current.mediaSearch()))
            jdbc.update("delete from uebung_medien where uebung_id = ?", id);
        catalog.refresh();
        access.logText(actor, AdminAccessService.CATALOG_UPDATED, id);
    }

    /** Aus- oder einblenden; bei Variantenketten die ganze Kette, damit die Progression nicht abreißt. */
    @Transactional
    public void setActive(User actor, String id, boolean active) {
        var entry = catalog.find(id).orElseThrow(() -> new ApiException("error.catalogNotFound"));
        List<String> ids = new ArrayList<>(catalog.chain(entry).stream().map(CatalogEntry::id).toList());
        if (!ids.contains(id)) ids.add(id);
        for (String chainId : ids) jdbc.update("update uebung set aktiv = ? where id = ?", active, chainId);
        catalog.refresh();
        access.logText(actor, active ? AdminAccessService.CATALOG_SHOWN : AdminAccessService.CATALOG_HIDDEN, id);
    }

    static String steps(Form f) {
        return switch (f.loadType()) {
            case "BODYWEIGHT" -> null;
            case "ASSISTED" -> "ASSIST";
            default -> f.equipment();
        };
    }

    static void validate(Form f) {
        String name = f.name() == null ? "" : f.name().trim();
        if (name.length() < 3 || name.length() > 80) throw new ApiException("error.catalogName");
        if (!GROUPS.contains(f.group())) throw new ApiException("error.catalogField");
        if (!EQUIPMENT.contains(f.equipment()) || !LOAD_TYPES.contains(f.loadType())) throw new ApiException("error.catalogField");
        boolean bwEquip = "BODYWEIGHT".equals(f.equipment());
        boolean bwLoad = "BODYWEIGHT".equals(f.loadType());
        if (bwEquip != bwLoad) throw new ApiException("error.catalogCombo");
        if ("PER_HAND".equals(f.loadType()) && !"DUMBBELL".equals(f.equipment())) throw new ApiException("error.catalogCombo");
        if ("ASSISTED".equals(f.loadType()) && !"MACHINE".equals(f.equipment())) throw new ApiException("error.catalogCombo");
        if (!bwLoad && (f.startFactor() == null || f.startFactor().compareTo(new BigDecimal("0.01")) < 0
                || f.startFactor().compareTo(new BigDecimal("3")) > 0)) throw new ApiException("error.catalogFactor");
        if (f.goals() == null || f.goals().isEmpty() || !Set.copyOf(GOALS).containsAll(f.goals()))
            throw new ApiException("error.catalogGoals");
        if (f.mediaSearch() != null && f.mediaSearch().length() > 80) throw new ApiException("error.catalogField");
    }

    static String slug(String name) {
        String s = SLUG.matcher(name.toLowerCase(Locale.ROOT).trim()).replaceAll("_").replaceAll("^_+|_+$", "");
        return s.length() > 40 ? s.substring(0, 40).replaceAll("_+$", "") : s;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
