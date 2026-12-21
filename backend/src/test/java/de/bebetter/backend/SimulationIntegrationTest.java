package de.bebetter.backend;

import de.bebetter.backend.service.AdminService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Wochensimulation: nur mit Admin-Freigabe, zurücksetzbar. */
class SimulationIntegrationTest extends Sprint5Support {

    @Autowired AdminService admin;

    @Test void withoutPermissionSimulationIsRejected() throws Exception {
        call(post("/simulation/next-week"), token, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Simulation is not enabled."));
        assertFalse(current().get("simulation").get("allowed").asBoolean());
    }

    @Test void daysCanBeSimulatedAndStateShowsSimulatedDate() throws Exception {
        call(post("/simulation/next-day"), token, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Simulation is not enabled."));
        assertFalse(result(call(get("/simulation"), token, null)).get("allowed").asBoolean());

        admin.setSimulation(user, true);
        assertEquals(1, result(call(post("/simulation/next-day"), token, null)).get("offsetDays").asInt());
        assertEquals(8, result(call(post("/simulation/next-week"), token, null)).get("offsetDays").asInt());
        var state = result(call(get("/simulation"), token, null));
        assertTrue(state.get("allowed").asBoolean());
        assertEquals(8, state.get("offsetDays").asInt());
        assertEquals(java.time.LocalDate.parse(state.get("date").asText()),
                time.today().plusDays(8));
        assertEquals(0, result(call(post("/simulation/reset"), token, null)).get("offsetDays").asInt());
        assertEquals(0, result(call(get("/simulation"), token, null)).get("offsetDays").asInt());
    }

    @Test void allowedUserJumpsWeeksAndCanEditAllSessions() throws Exception {
        admin.setSimulation(user, true);
        assertTrue(admin.user(user).canSimulate());
        var before = current();
        assertTrue(before.get("simulation").get("allowed").asBoolean());
        // Simulierende Nutzer dürfen auch spätere Einheiten der Woche eintragen
        assertTrue(before.get("sessions").get(2).get("available").asBoolean());

        result(call(post("/marks"), token, Map.of("sessionId", session, "planExerciseId", exercise,
                "done", true, "weight", 4, "reps", 15, "allSetsTopRange", true)));

        var sim = result(call(post("/simulation/next-week"), token, null));
        assertEquals(7, sim.get("offsetDays").asInt());
        var next = current();
        assertEquals(monday.plusWeeks(1).toString(), next.get("weekStart").asText());
        assertNotEquals(plan, next.get("planId").asLong());
        assertTrue(jdbc.queryForObject("SELECT ausgewertet FROM trainingsplan WHERE id = ?",
                Boolean.class, plan));

        // Eintrag in der simulierten Woche, dann zurücksetzen
        var e = next.get("sessions").get(2).get("exercises").get(0);
        var body = new java.util.HashMap<String, Object>(Map.of(
                "sessionId", next.get("sessions").get(2).get("sessionId").asLong(),
                "planExerciseId", e.get("planExerciseId").asLong(), "done", true, "reps", 12));
        if (!e.get("bodyweight").asBoolean()) body.put("weight", 5);
        result(call(post("/marks"), token, body));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM trainingsergebnis WHERE nutzer_id = ?",
                Integer.class, user));

        var reset = result(call(post("/simulation/reset"), token, null));
        assertEquals(0, reset.get("offsetDays").asInt());
        var back = current();
        assertEquals(plan, back.get("planId").asLong());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM trainingsplan WHERE nutzer_id = ?",
                Integer.class, user));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM trainingsergebnis WHERE nutzer_id = ?",
                Integer.class, user));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM uebung_stand WHERE nutzer_id = ?",
                Integer.class, user));
        // Echte Woche ist wieder bearbeitbar
        assertTrue(back.get("sessions").get(0).get("available").asBoolean());
    }

    @Test void revokingPermissionResetsSimulatedWeeks() throws Exception {
        admin.setSimulation(user, true);
        result(call(post("/simulation/next-week"), token, null));
        result(call(post("/simulation/next-week"), token, null));
        admin.setSimulation(user, false);
        assertEquals(0, jdbc.queryForObject("SELECT zeit_versatz_tage FROM nutzer WHERE id = ?",
                Integer.class, user));
        assertEquals(plan, current().get("planId").asLong());
        assertFalse(current().get("sessions").get(2).get("available").asBoolean());
    }

    @Test void adminCannotGetSimulationPermission() {
        adminToken();
        Long adminId = cleanup.get(cleanup.size() - 1);
        assertThrows(de.bebetter.backend.web.ApiException.class,
                () -> admin.setSimulation(adminId, true));
    }
}
