package de.bebetter.backend;

import de.bebetter.backend.domain.FitnessLevel;
import de.bebetter.backend.domain.PlanExercise;
import de.bebetter.backend.domain.TrainingPlan;
import de.bebetter.backend.domain.TrainingSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Vorschlag „Wechsel auf Fortgeschritten“ über die API. */
class LevelSuggestionIntegrationTest extends Sprint5Support {

    static final List<String> TWO = List.of("leg_press", "lat_pulldown");

    /**
     * 13 Wochen nach {@code monday} je 3 Trainings mit Beinpresse und Latzug. Die Beinpresse steigt
     * nur in den ersten 8 Wochen, der Latzug nur wenn {@code latStillGrows}.
     */
    void history(boolean latStillGrows) {
        for (int week = 1; week <= 13; week++) {
            LocalDate start = monday.plusWeeks(week);
            var p = new TrainingPlan(user, start, time.now());
            for (int i = 0; i < 3; i++) {
                var s = new TrainingSession(String.valueOf((char) ('A' + i)), i + 1, start.plusDays(i * 2));
                for (int j = 0; j < TWO.size(); j++) {
                    s.addExercise(new PlanExercise(j + 1, TWO.get(j), "legs", 3, "8-12",
                            new BigDecimal("40"), 10));
                }
                p.addSession(s);
            }
            p = plans.saveAndFlush(p);
            for (var s : p.getSessions()) {
                for (var e : s.getExercises()) {
                    boolean grows = week < 8 || (latStillGrows && e.getExerciseId().equals("lat_pulldown"));
                    int kg = 40 + (grows ? week : 7) * 2;
                    jdbc.update("""
                            insert into trainingsergebnis (nutzer_id, uebung_id, plan_uebung_id,
                              trainingsdatum, gewicht_kg, wiederholungen, vorgabe_geschafft,
                              obergrenze_alle_saetze, erstellt_am, aktualisiert_am)
                            values (?, ?, ?, ?, ?, 10, true, false, ?, ?)""",
                            user, e.getExerciseId(), e.getId(), s.getDate(), kg,
                            OffsetDateTime.now(), OffsetDateTime.now());
                }
            }
        }
        day(monday.plusWeeks(14));
    }

    @Test void newUserSeesNothing() throws Exception {
        var s = result(call(get("/profile/level-suggestion"), token, null));
        assertFalse(s.get("show").asBoolean());
        assertEquals("beginner", s.get("level").asText());
        assertEquals(12, s.get("minWeeks").asInt());
        assertEquals(24, s.get("minTrainings").asInt());
    }

    @Test void halfStillProgressingMeansNoSuggestion() throws Exception {
        history(true);
        var s = result(call(get("/profile/level-suggestion"), token, null));
        assertEquals(2, s.get("checked").asInt());
        assertEquals(1, s.get("progressed").asInt());
        assertFalse(s.get("show").asBoolean());
    }

    @Test void stalledBeginnerCanAcceptForNextMonday() throws Exception {
        history(false);
        var s = result(call(get("/profile/level-suggestion"), token, null));
        assertTrue(s.get("show").asBoolean());
        assertTrue(s.get("weeks").asInt() >= 12);
        assertEquals(39, s.get("trainings").asInt());
        assertEquals(0, s.get("progressed").asInt());

        var after = result(call(post("/profile/level-suggestion/accept"), token, null));
        assertFalse(after.get("show").asBoolean());
        assertEquals("advanced", after.get("level").asText());
        var profile = profiles.findById(user).orElseThrow();
        assertEquals(FitnessLevel.ADVANCED, profile.getFitnessLevel());
        assertEquals(monday.plusWeeks(15), profile.getReplanFrom());
    }

    @Test void laterHidesItForFourWeeks() throws Exception {
        history(false);
        var s = result(call(post("/profile/level-suggestion/dismiss"), token, null));
        assertFalse(s.get("show").asBoolean());
        assertEquals("beginner", s.get("level").asText());
        day(monday.plusWeeks(17));
        assertFalse(result(call(get("/profile/level-suggestion"), token, null)).get("show").asBoolean());
        // Nach 4 Wochen ohne Training gibt es nichts mehr zu vergleichen – also auch kein Vorschlag;
        // mit der Pause allein ist er aber wieder frei:
        jdbc.update("update profil set level_vorschlag_ausgeblendet = ? where nutzer_id = ?",
                monday.plusWeeks(14).minusWeeks(4), user);
        day(monday.plusWeeks(14));
        assertTrue(result(call(get("/profile/level-suggestion"), token, null)).get("show").asBoolean());
    }

    @Test void catalogMarksAdvancedExercisesAsLockedForBeginners() throws Exception {
        var items = result(call(get("/catalog"), token, null));
        boolean sawLocked = false;
        for (var item : items) {
            boolean locked = item.get("locked").asBoolean();
            if (locked) {
                sawLocked = true;
                assertTrue(item.get("advancedOnly").asBoolean());
                assertFalse(item.get("fits").asBoolean());
            }
            if (!item.get("advancedOnly").asBoolean()) assertFalse(locked);
        }
        assertTrue(sawLocked);
    }
}
