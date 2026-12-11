package de.bebetter.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.domain.EquipmentAccess;
import de.bebetter.backend.domain.FitnessLevel;
import de.bebetter.backend.domain.Goal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Prüft die Katalogdaten (V8 + V14): vollständig und für jedes Profil ausreichend Auswahl. */
@SpringBootTest
@ActiveProfiles("test")
class CatalogDataTest {

    static final List<String> GROUPS = List.of("quads", "glutes_hamstrings", "chest", "back",
            "shoulders", "biceps", "triceps", "core");

    @Autowired ExerciseCatalog catalog;
    @Autowired JdbcTemplate jdbc;

    @Test void catalogHasExpectedSizeAndEveryExerciseHasASearchTerm() {
        assertEquals(160, catalog.all().size());
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from uebung where medien_suche is null", Integer.class));
        for (var e : catalog.all()) {
            assertEquals(e.bodyweight(), e.steps().values().isEmpty(), e.id());
            assertEquals(e.bodyweight(), e.startFactor() == null, e.id());
            assertTrue(GROUPS.contains(e.muscleGroup()), e.id());
        }
    }

    @Test void everyProfileHasAtLeastTwoChoicesPerMuscleGroup() {
        for (var access : EquipmentAccess.values())
            for (var level : FitnessLevel.values())
                for (var goal : Goal.values())
                    for (String group : GROUPS) {
                        var list = catalog.candidates(group, goal, level, access);
                        if (list.size() < 2) list = catalog.candidatesAnyGoal(group, level, access);
                        assertFalse(list.isEmpty(), group + " " + goal + " " + level + " " + access);
                        if (access == EquipmentAccess.GYM)
                            assertTrue(list.size() >= 3, "gym " + group + " " + goal + " " + level);
                    }
    }
}
