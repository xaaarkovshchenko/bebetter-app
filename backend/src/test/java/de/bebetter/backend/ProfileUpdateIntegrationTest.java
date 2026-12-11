package de.bebetter.backend;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
// KI-Log Nr. 17,33
class ProfileUpdateIntegrationTest extends Sprint5Support {

    @Test void changedProfileKeepsCurrentPlanAndItsResult() throws Exception {
        var mark = result(call(post("/marks"), token, Map.of("sessionId", session,
                "planExerciseId", exercise, "done", true, "weight", 4, "reps", 10)));
        var profile = update(changedProfile());
        assertEquals(monday.plusWeeks(1).toString(), profile.get("nextPlanFrom").asText());
        var p = current();
        assertEquals(plan, p.get("planId").asLong());
        var e = p.get("sessions").get(0).get("exercises").get(0);
        assertEquals(mark.get("id"), e.get("mark").get("id"));
        assertEquals(3.5, e.get("weight").asDouble());
        assertEquals(2, e.get("sets").asInt());
    }

    @Test void nextWeekUsesNewDaysGoalLevelAndBodyData() throws Exception {
        update(changedProfile());
        day(monday.plusWeeks(1));
        var next = current();
        assertNotEquals(plan, next.get("planId").asLong());
        assertEquals(monday.plusWeeks(1).plusDays(1).toString(),   // Dienstag
                next.get("sessions").get(0).get("date").asText());
        for (var s : next.get("sessions")) {
            for (var e : s.get("exercises")) {
                assertEquals(3, e.get("sets").asInt());
                assertEquals("8-12", e.get("reps").asText());
                assertTrue(e.get("mark").isNull());
            }
        }
        assertNull(profiles.findById(user).orElseThrow().getReplanFrom());
        // Fortgeschritten: 6 Übungen pro Einheit
        assertEquals(6, next.get("sessions").get(0).get("exercises").size());
    }

    @Test void identicalProfileSchedulesNothing() throws Exception {
        assertTrue(update(json.readTree(PlanIntegrationTest.PROFILE)).get("nextPlanFrom").isNull());
    }

    @Test void equipmentChangeLimitsNextWeekToAvailableExercises() throws Exception {
        var body = (ObjectNode) json.readTree(PlanIntegrationTest.PROFILE);
        ((ObjectNode) body.get("training")).put("equipment", "bodyweight");
        assertEquals("bodyweight", update(body).get("training").get("equipment").asText());
        day(monday.plusWeeks(1));
        for (var s : current().get("sessions"))
            for (var e : s.get("exercises")) {
                assertEquals("bodyweight", e.get("equipment").asText());
                assertTrue(e.get("weight").isNull());
            }
    }

    // KI-Log Nr. 33: Geschlecht beeinflusst jetzt die Startgewichte
    @Test void genderOnlyChangeSchedulesNewStartValues() throws Exception {
        var body = json.readTree(PlanIntegrationTest.PROFILE);
        ((ObjectNode) body.get("personal")).put("gender", "female");
        assertEquals(monday.plusWeeks(1).toString(), update(body).get("nextPlanFrom").asText());
    }

    @Test void invalidProfileLeavesStoredValuesUntouched() throws Exception {
        var body = changedProfile();
        ((ObjectNode) body.get("training")).putArray("trainingDays").add("MON").add("TUE").add("FRI");
        call(put("/profile"), token, body).andExpect(status().isBadRequest());
        assertEquals(new BigDecimal("78.5"), profiles.findById(user).orElseThrow().getWeightKg());
        assertNull(profiles.findById(user).orElseThrow().getReplanFrom());
    }

    @Test void lateEditDoesNotApplyToAlreadyMissedWeeks() throws Exception {
        day(monday.plusWeeks(2));
        var saved = update(changedProfile());
        assertEquals(monday.plusWeeks(3).toString(), saved.get("nextPlanFrom").asText());
        // Die nachgeholten Wochen nutzen noch das alte Profil (Anfänger: 5 Übungen, Mo/Mi/Fr)
        var p = current();
        assertEquals(monday.plusWeeks(2).toString(), p.get("sessions").get(0).get("date").asText());
        assertEquals(5, p.get("sessions").get(0).get("exercises").size());
    }

    @ParameterizedTest
    @CsvSource({"age,65", "height,170", "weight,90"})
    void eachBodyFactorAloneSchedulesNewStartValues(String field, int value) throws Exception {
        var body = json.readTree(PlanIntegrationTest.PROFILE);
        ((ObjectNode) body.get("personal")).put(field, value);
        assertEquals(monday.plusWeeks(1).toString(), update(body).get("nextPlanFrom").asText());
        assertEquals(3.5, current().get("sessions").get(0).get("exercises").get(0)
                .get("weight").asDouble());
    }

    @Test void editBeforeFirstPlanIsUsedImmediatelyForFirstGeneration() throws Exception {
        jdbc.update("DELETE FROM trainingsplan WHERE nutzer_id = ?", user);
        assertTrue(update(changedProfile()).get("nextPlanFrom").isNull());
        result(call(post("/plans"), token, null));
        assertEquals(3, current().get("sessions").get(0).get("exercises").get(0)
                .get("sets").asInt());
    }
}