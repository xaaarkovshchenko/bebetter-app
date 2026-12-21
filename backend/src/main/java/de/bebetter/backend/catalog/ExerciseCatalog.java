package de.bebetter.backend.catalog;

import de.bebetter.backend.domain.EquipmentAccess;
import de.bebetter.backend.domain.FitnessLevel;
import de.bebetter.backend.domain.Goal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Eigener Übungskatalog (Tabellen uebung und gewichtsstufe, Flyway V8).
 * Der Katalog ist klein, daher wird er einmal geladen; der Admin kann ihn pflegen (refresh nach jeder Änderung).
 */
@Component
public class ExerciseCatalog {

    private final JdbcTemplate jdbc;
    private volatile Map<String, CatalogEntry> entries;
    private volatile java.util.Set<String> hidden = java.util.Set.of();

    public ExerciseCatalog(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private Map<String, CatalogEntry> entries() {
        Map<String, CatalogEntry> loaded = entries;
        if (loaded == null) {
            synchronized (this) {
                if (entries == null) entries = load();
                loaded = entries;
            }
        }
        return loaded;
    }

    private Map<String, CatalogEntry> load() {
        Map<String, List<BigDecimal>> steps = new HashMap<>();
        jdbc.query("select code, gewicht_kg from gewichtsstufe order by code, gewicht_kg",
                rs -> {
                    steps.computeIfAbsent(rs.getString("code"), k -> new ArrayList<>())
                            .add(rs.getBigDecimal("gewicht_kg"));
                });
        Map<String, CatalogEntry> result = new LinkedHashMap<>();
        java.util.Set<String> hide = new java.util.HashSet<>();
        jdbc.query("select * from uebung order by id", rs -> {
            if (!rs.getBoolean("aktiv")) hide.add(rs.getString("id"));
            String stepCode = rs.getString("gewichtsstufen");
            var goals = EnumSet.noneOf(Goal.class);
            Arrays.stream(rs.getString("ziele").split(","))
                    .map(String::trim).map(Goal::valueOf).forEach(goals::add);
            var entry = new CatalogEntry(
                    rs.getString("id"), rs.getString("name"), rs.getString("muskelgruppe"),
                    Equipment.valueOf(rs.getString("ausstattung")),
                    LoadType.valueOf(rs.getString("lastart")),
                    stepCode == null ? WeightSteps.NONE
                            : new WeightSteps(steps.getOrDefault(stepCode, List.of())),
                    rs.getBigDecimal("startfaktor"), rs.getBoolean("nur_fortgeschritten"),
                    goals, rs.getString("leichter_id"), rs.getString("schwerer_id"));
            result.put(entry.id(), entry);
        });
        hidden = java.util.Set.copyOf(hide);
        return Map.copyOf(result);
    }

    /** Katalog neu laden, z. B. nachdem der Admin eine Übung geändert hat. */
    public synchronized void refresh() {
        entries = load();
    }

    /** Vom Admin ausgeblendet: nicht mehr für neue Pläne, Alternativen und die Katalogseite. */
    public boolean isHidden(String id) {
        entries();
        return hidden.contains(id);
    }

    /** Alle sichtbaren (nicht ausgeblendeten) Übungen. */
    public Collection<CatalogEntry> visible() {
        return entries().values().stream().filter(e -> !hidden.contains(e.id())).toList();
    }

    public Optional<CatalogEntry> find(String id) {
        return Optional.ofNullable(id == null ? null : entries().get(id));
    }

    public Collection<CatalogEntry> all() {
        return entries().values();
    }

    /** Einfachste Variante einer Kette (oder die Übung selbst). */
    public CatalogEntry root(CatalogEntry e) {
        CatalogEntry current = e;
        int guard = 0;
        while (current.easierId() != null && guard++ < 20) {
            current = entries().get(current.easierId());
        }
        return current;
    }

    /** Variantenkette von leicht nach schwer, beginnend bei der Wurzel. */
    public List<CatalogEntry> chain(CatalogEntry e) {
        List<CatalogEntry> chain = new ArrayList<>();
        CatalogEntry current = root(e);
        while (current != null && chain.size() < 20) {
            chain.add(current);
            current = current.harderId() == null ? null : entries().get(current.harderId());
        }
        return chain;
    }

    /**
     * Passende Übungen einer Muskelgruppe, je Variantenkette nur die Wurzel, sortiert nach ID.
     * Fortgeschrittenen-Übungen nur für Fortgeschrittene.
     */
    public List<CatalogEntry> candidates(String muscleGroup, Goal goal, FitnessLevel level,
                                         EquipmentAccess access) {
        return entries().values().stream()
                .filter(e -> !hidden.contains(e.id()))
                .filter(e -> e.muscleGroup().equals(muscleGroup))
                .filter(e -> e.easierId() == null)
                .filter(e -> e.equipment().availableWith(access))
                .filter(e -> e.goals().contains(goal))
                .filter(e -> !e.advancedOnly() || level == FitnessLevel.ADVANCED)
                .sorted(Comparator.comparing(CatalogEntry::id))
                .collect(Collectors.toList());
    }

    /** Wie candidates, aber ohne Zielfilter (Rückfall bei zu wenigen Übungen). */
    public List<CatalogEntry> candidatesAnyGoal(String muscleGroup, FitnessLevel level,
                                                EquipmentAccess access) {
        return entries().values().stream()
                .filter(e -> !hidden.contains(e.id()))
                .filter(e -> e.muscleGroup().equals(muscleGroup))
                .filter(e -> e.easierId() == null)
                .filter(e -> e.equipment().availableWith(access))
                .filter(e -> !e.advancedOnly() || level == FitnessLevel.ADVANCED)
                .sorted(Comparator.comparing(CatalogEntry::id))
                .collect(Collectors.toList());
    }
}
