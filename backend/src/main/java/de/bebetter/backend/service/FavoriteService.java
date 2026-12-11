package de.bebetter.backend.service;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.web.ApiException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Lieblingsübungen: gespeichert wird die Grundübung (root) der Varianten-Kette. */
@Service
public class FavoriteService {

    private final JdbcTemplate jdbc;
    private final ExerciseCatalog catalog;

    public FavoriteService(JdbcTemplate jdbc, ExerciseCatalog catalog) {
        this.jdbc = jdbc;
        this.catalog = catalog;
    }

    /** IDs der Grundübungen, die der Nutzer markiert hat. */
    public Set<String> roots(Long userId) {
        return new HashSet<>(jdbc.queryForList(
                "select uebung_id from lieblingsuebung where nutzer_id = ?", String.class, userId));
    }

    public boolean isFavorite(Set<String> roots, String exerciseId) {
        return catalog.find(exerciseId).map(e -> roots.contains(catalog.root(e).id())).orElse(false);
    }

    public void add(Long userId, String exerciseId) {
        jdbc.update("insert into lieblingsuebung (nutzer_id, uebung_id) values (?, ?) on conflict do nothing",
                userId, root(exerciseId));
    }

    public void remove(Long userId, String exerciseId) {
        jdbc.update("delete from lieblingsuebung where nutzer_id = ? and uebung_id = ?",
                userId, root(exerciseId));
    }

    public List<String> list(Long userId) {
        return roots(userId).stream().sorted().toList();
    }

    private String root(String exerciseId) {
        CatalogEntry entry = catalog.find(exerciseId)
                .orElseThrow(() -> new ApiException("Exercise not found."));
        return catalog.root(entry).id();
    }
}
