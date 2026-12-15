package de.bebetter.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import de.bebetter.backend.domain.PlanExercise;
import de.bebetter.backend.domain.TrainingPlan;
import de.bebetter.backend.domain.TrainingSession;
import de.bebetter.backend.dto.MarkRequest;
import de.bebetter.backend.catalog.ExerciseCatalog;
import de.bebetter.backend.repository.ProfileRepository;
import de.bebetter.backend.service.PlanGenerator;
import de.bebetter.backend.service.ResultService;
import de.bebetter.backend.repository.TrainingPlanRepository;
import de.bebetter.backend.service.MarkService;
import de.bebetter.backend.service.TimeProvider;
import de.bebetter.backend.service.WeekChangeService;
import de.bebetter.backend.web.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
// KI-Log Nr. 15, 31, 32
/** Ohne äußere Testtransaktion: Aufrufe committen wie im Betrieb; Aufräumen in @AfterEach. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TrainingIntegrationTest {

    static final String PASSWORD = "Secure123!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired TrainingPlanRepository plans;
    @Autowired WeekChangeService weekChange;
    @Autowired MarkService marks;
    @Autowired PlanGenerator generator;
    @Autowired ResultService results;
    @Autowired ExerciseCatalog catalog;
    @Autowired ProfileRepository profiles;
    @MockitoBean TimeProvider time;   // fachliche Zeit steuerbar; JWT bleibt auf echter Uhr

    static final List<List<String>> PLAN = List.of(
            List.of("dumbbell_bench_press", "one_arm_dumbbell_row", "leg_press", "lateral_raise", "push_up"),
            List.of("incline_dumbbell_press", "lat_pulldown", "leg_press", "dumbbell_shoulder_press", "glute_bridge"),
            List.of("chest_press_machine", "seated_cable_row", "goblet_squat", "dumbbell_curl", "crunch"));

    long user; String token; long plan; long session; long exercise;
    final LocalDate monday = LocalDate.of(2026, 10, 19);

    @BeforeEach void setup() throws Exception {
        day(monday);
        var a = register("Training Test");
        user = a.get("userId").asLong();
        token = a.get("token").asText();
        mvc.perform(post("/profile").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(PlanIntegrationTest.PROFILE))
                .andExpect(status().isOk());
        // Plan direkt anlegen: A/B/C an Mo/Mi/Fr, je 5 Katalogübungen, die 5. ist Körpergewicht.
        // A und B enthalten beide leg_press (für letztes/bestes Ergebnis über mehrere Trainings).
        var p = new TrainingPlan(user, monday, time.now());
        for (int i = 0; i < 3; i++) {
            var s = new TrainingSession(String.valueOf((char) ('A' + i)), i + 1,
                    monday.plusDays(i * 2));
            for (int j = 0; j < 5; j++) {
                String id = PLAN.get(i).get(j);
                s.addExercise(new PlanExercise(j + 1, id, catalog.find(id).orElseThrow().muscleGroup(),
                        2, "12-15", j == 4 ? null : new BigDecimal("3.5"), 12));
            }
            p.addSession(s);
        }
        p = plans.saveAndFlush(p);
        plan = p.getId();
        session = p.getSessions().get(0).getId();
        exercise = p.getSessions().get(0).getExercises().get(0).getId();
    }

    @AfterEach void clean() {
        deleteUser(user);
    }

    // ---- Helfer ----

    void day(LocalDate d) {
        when(time.today()).thenReturn(d);
        when(time.now()).thenReturn(d.atStartOfDay(ZoneId.of("Europe/Berlin")).toOffsetDateTime());
    }

    JsonNode register(String name) throws Exception {
        String email = UUID.randomUUID() + "@example.org";
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(
                        json.writeValueAsString(Map.of("name", name, "email", email, "password", PASSWORD, "acceptTerms", true, "healthConsent", true))))
                .andExpect(status().isOk());
        return json.readTree(mvc.perform(post("/auth").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    void deleteUser(long id) {
        jdbc.update("DELETE FROM trainingsplan WHERE nutzer_id = ?", id);
        jdbc.update("DELETE FROM profil WHERE nutzer_id = ?", id);
        jdbc.update("DELETE FROM nutzer WHERE id = ?", id);
    }

    JsonNode postMark(Map<String, Object> body) throws Exception {
        return json.readTree(mvc.perform(post("/marks").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    // KI-Log Nr. 32: neues Format, nur done
    JsonNode mark(long s, long e, boolean done) throws Exception {
        var body = new LinkedHashMap<String, Object>();
        body.put("sessionId", s);
        body.put("planExerciseId", e);
        body.put("done", done);
        return postMark(body);
    }

    // Ergebnis ohne Angabe zu allen Sätzen
    JsonNode mark(long s, long e, boolean done, Object weight, int reps) throws Exception {
        var body = new LinkedHashMap<String, Object>();
        body.put("sessionId", s);
        body.put("planExerciseId", e);
        body.put("done", done);
        body.put("weight", weight);
        body.put("reps", reps);
        return postMark(body);
    }

    JsonNode mark(long s, long e, boolean done, Object weight, int reps, boolean allSets)
            throws Exception {
        var body = new LinkedHashMap<String, Object>();
        body.put("sessionId", s);
        body.put("planExerciseId", e);
        body.put("done", done);
        body.put("weight", weight);
        body.put("reps", reps);
        body.put("allSetsTopRange", allSets);
        return postMark(body);
    }

    JsonNode exerciseOf(int sessionIndex, int position) throws Exception {
        return read().get("sessions").get(sessionIndex).get("exercises").get(position);
    }

    long sessionId(int index) {
        return jdbc.queryForObject("SELECT id FROM einheit WHERE plan_id = ? AND position_nr = ?",
                Long.class, plan, index + 1);
    }

    long planExercise(int sessionIndex, int position) {
        return jdbc.queryForObject("SELECT id FROM plan_uebung WHERE einheit_id = ? AND position_nr = ?",
                Long.class, sessionId(sessionIndex), position + 1);
    }

    /** Nächster Vorschlag für eine Katalogübung aus dem aktuellen Stand (wie beim Wochenplan). */
    PlanGenerator.Planned next(String exerciseId, LocalDate date) {
        var profile = profiles.findById(user).orElseThrow();
        return generator.plan(catalog.find(exerciseId).orElseThrow(), profile,
                results.standings(user), date);
    }

    JsonNode read() throws Exception {
        return json.readTree(mvc.perform(get("/plans/current")
                        .header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    // ---- Speichern und Korrigieren ----

    @Test void successThenCorrectionKeepsOneRowAndUnchangedTarget() throws Exception {
        var first = mark(session, exercise, true, 4.0, 10);
        var second = mark(session, exercise, false, 2.5, 6);
        assertEquals(first.get("id"), second.get("id"));
        assertTrue(second.get("done").asBoolean());   // mit Ergebnis gilt die Übung als erledigt
        assertEquals(6, second.get("reps").asInt());
        assertEquals(2.5, second.get("weight").asDouble());
        assertEquals(1, count("SELECT COUNT(*) FROM markierung WHERE plan_uebung_id = ?", exercise));
        assertEquals(1, count("SELECT COUNT(*) FROM trainingsergebnis WHERE plan_uebung_id = ?", exercise));
        assertEquals(0, new BigDecimal("3.5").compareTo(jdbc.queryForObject(
                "SELECT gewicht_kg FROM plan_uebung WHERE id = ?", BigDecimal.class, exercise)));
        var e = read().get("sessions").get(0).get("exercises").get(0);
        assertEquals(second.get("id"), e.get("mark").get("id"));
    }

    @Test void futureSessionRejectedEvenWithValidValues() throws Exception {
        var s = read().get("sessions").get(1);
        mvc.perform(post("/marks").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                                "sessionId", s.get("sessionId").asLong(),
                                "planExerciseId", s.get("exercises").get(0).get("planExerciseId").asLong(),
                                "done", true, "weight", 4, "reps", 10))))
                .andExpect(jsonPath("$.message").value("Session is not editable."));
        assertFalse(s.get("available").asBoolean());
    }

    @Test void sundayStillEditableButMondayIsClosed() throws Exception {
        day(monday.plusDays(6));
        mark(session, exercise, true, 4, 10);
        day(monday.plusWeeks(1));
        mvc.perform(post("/marks").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                                "sessionId", session, "planExerciseId", exercise,
                                "done", false, "weight", 4, "reps", 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Session is not editable."));
    }

    @Test void bodyweightStoresNullWeightAndActualReps() throws Exception {
        var e = read().get("sessions").get(0).get("exercises").get(4);
        assertEquals("BODYWEIGHT", e.get("loadType").asText());
        // Gewicht wird bei Körpergewicht ignoriert
        var result = mark(session, e.get("planExerciseId").asLong(), false, 20, 6);
        assertTrue(result.get("weight").isNull());
        assertEquals(6, result.get("reps").asInt());
    }

    @Test void resultIsStoredAndShownAsLastAndBest() throws Exception {
        var result = mark(session, exercise, false, 4.0, 10, true);  // done/allSets vom Client ignoriert
        assertTrue(result.get("done").asBoolean());
        assertEquals(4.0, result.get("weight").asDouble());
        assertEquals(10, result.get("reps").asInt());
        var e = exerciseOf(0, 0);
        assertFalse(e.get("result").get("targetMet").asBoolean());   // Ziel 15, geschafft 10
        assertFalse(e.get("result").get("allSetsTopRange").asBoolean());
        assertEquals(10, e.get("result").get("reps").asInt());
        assertEquals(10, e.get("last").get("reps").asInt());
        assertEquals(4.0, e.get("best").get("weight").asDouble());
        assertFalse(e.get("swappable").asBoolean());
        // Vorgabe der laufenden Woche bleibt unverändert
        assertEquals(3.5, e.get("weight").asDouble());
    }

    @Test void profileSummaryCountsTrainingDaysVolumeAndLongestStreak() throws Exception {
        mark(session, exercise, false, 4.0, 10);   // Kurzhantel je Hand: 4 kg × 2 × 10 Wdh × 2 Sätze
        mark(session, planExercise(0, 4), false, null, 12);   // Körpergewicht zählt nicht zum Volumen
        JsonNode summary = summary();
        assertEquals(1, summary.get("trainings").asInt());
        assertEquals(0, summary.get("longestStreak").asInt());
        assertEquals(160, summary.get("volumeKg").asInt());

        day(monday.plusDays(2));
        mark(sessionId(1), planExercise(1, 0), false, 4.0, 10);
        day(monday.plusDays(4));
        mark(sessionId(2), planExercise(2, 4), false, null, 15);
        summary = summary();
        assertEquals(3, summary.get("trainings").asInt());
        assertEquals(1, summary.get("longestStreak").asInt());   // laufende Woche ist voll
    }

    JsonNode summary() throws Exception {
        return json.readTree(mvc.perform(get("/records/summary").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test void resultsOutsideTheRangeAreAccepted() throws Exception {
        var result = mark(session, exercise, false, 3.5, 6);
        assertEquals(6, result.get("reps").asInt());
    }

    // KI-Log Nr. 32: neues Format ohne Istwerte
    @Test void doneOnlyPayloadIsAccepted() throws Exception {
        var result = mark(session, exercise, true);
        assertTrue(result.get("done").asBoolean());
        var corrected = mark(session, exercise, false);
        assertEquals(result.get("id"), corrected.get("id"));
        assertFalse(corrected.get("done").asBoolean());
    }

    @Test void invalidOrMissingValuesDoNotWrite() throws Exception {
        for (String payload : List.of(
                "{}",
                "{\"done\":null}",
                "{\"done\":\"maybe\"}",
                "{\"done\":true,\"weight\":4,\"reps\":0}",
                "{\"done\":true,\"weight\":4,\"reps\":201}",
                "{\"done\":true,\"reps\":10}",
                "{\"done\":true,\"weight\":4}",
                "{\"done\":true,\"weight\":600,\"reps\":10}",
                "{\"done\":true,\"weight\":3.333,\"reps\":10}")) {
            var body = (ObjectNode) json.readTree(payload);
            body.put("sessionId", session);
            body.put("planExerciseId", exercise);
            mvc.perform(post("/marks").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(0, count("SELECT COUNT(*) FROM markierung WHERE plan_uebung_id = ?", exercise));
        assertEquals(0, count("SELECT COUNT(*) FROM trainingsergebnis WHERE plan_uebung_id = ?", exercise));
    }

    // ---- Zugriffsschutz ----

    @Test void wrongSessionAndOtherOwnerCannotMarkExercise() throws Exception {
        mvc.perform(post("/marks").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                                "sessionId", session + 99999, "planExerciseId", exercise,
                                "done", true, "weight", 4, "reps", 10))))
                .andExpect(jsonPath("$.message").value("Exercise not found."));

        var other = register("Other");
        long otherId = other.get("userId").asLong();
        try {
            mvc.perform(post("/profile").header("Authorization", "Bearer " + other.get("token").asText())
                            .contentType(MediaType.APPLICATION_JSON).content(PlanIntegrationTest.PROFILE))
                    .andExpect(status().isOk());
            assertThrows(ApiException.class, () -> marks.save(otherId,
                    new MarkRequest(session, exercise, true)));
        } finally {
            deleteUser(otherId);
        }
    }

    @Test void missingTokenIsRejected() throws Exception {
        mvc.perform(post("/marks").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Token is wrong."));
    }

    @Test void adminCannotUseNormalTrainingEndpoint() throws Exception {
        jdbc.update("UPDATE nutzer SET rolle = 'ADMIN' WHERE id = ?", user);
        String email = jdbc.queryForObject("SELECT email FROM nutzer WHERE id = ?", String.class, user);
        var auth = json.readTree(mvc.perform(post("/auth").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/marks").header("Authorization", "Bearer " + auth.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Access denied."));
    }

    // ---- Wochenabschluss ----

    @Test void partialUnitPreservesFalseMarkAndFillsOnlyMissing() throws Exception {
        var existing = mark(session, exercise, false, 3, 6);
        day(monday.plusWeeks(1));
        var current = read();
        assertNotEquals(plan, current.get("planId").asLong());
        String bySession = "SELECT COUNT(*) FROM markierung m JOIN plan_uebung u "
                + "ON u.id = m.plan_uebung_id WHERE u.einheit_id = ?";
        assertEquals(5, count(bySession, session));
        assertEquals(4, count(bySession + " AND m.automatisch", session));
        assertEquals(existing.get("id").asLong(), jdbc.queryForObject(
                "SELECT id FROM markierung WHERE plan_uebung_id = ?", Long.class, exercise));
        assertEquals(6, count("SELECT wiederholungen FROM trainingsergebnis WHERE plan_uebung_id = ?", exercise));
        assertFalse(current.get("sessions").get(0).get("carried").asBoolean());
        assertTrue(current.get("sessions").get(1).get("carried").asBoolean());
        for (var s : current.get("sessions")) {
            for (var e : s.get("exercises")) {
                assertTrue(e.get("mark").isNull());
                assertEquals("15", e.get("reps").asText());
                assertEquals(2, e.get("sets").asInt());
            }
        }
    }

    @Test void entirelyUnmarkedUnitIsCarriedWithoutInventedFailures() throws Exception {
        day(monday.plusWeeks(1));
        var current = read();
        assertTrue(current.get("sessions").get(0).get("carried").asBoolean());
        assertEquals(0, count("SELECT COUNT(*) FROM markierung m JOIN plan_uebung u "
                + "ON u.id = m.plan_uebung_id WHERE u.einheit_id = ?", session));
    }

    @Test void fullyMarkedUnitGetsNoAutomaticRows() throws Exception {
        for (var e : read().get("sessions").get(0).get("exercises"))
            mark(session, e.get("planExerciseId").asLong(), true,
                    e.get("bodyweight").asBoolean() ? null : 4, 10);
        assertEquals("DONE", read().get("sessions").get(0).get("status").asText());
        day(monday.plusWeeks(1));
        read();
        assertEquals(0, count("SELECT COUNT(*) FROM markierung m JOIN plan_uebung u "
                + "ON u.id = m.plan_uebung_id WHERE u.einheit_id = ? AND m.automatisch", session));
    }

    @Test void severalMissedWeeksAndRepeatedReadStayIdempotent() throws Exception {
        day(monday.plusWeeks(3));
        var first = read();
        var second = read();
        assertEquals(first.get("planId"), second.get("planId"));
        assertEquals(monday.plusWeeks(3).toString(), first.get("weekStart").asText());
        assertEquals(4, count("SELECT COUNT(*) FROM trainingsplan WHERE nutzer_id = ?", user));
        assertEquals(3, count("SELECT COUNT(*) FROM trainingsplan WHERE nutzer_id = ? AND ausgewertet", user));
    }

    @Test void sundayDoesNotRollover() throws Exception {
        day(monday.plusDays(6));
        assertEquals(plan, read().get("planId").asLong());
    }

    // ---- Fortschritt: Gesundheit 2 × 15 (Grenzen 18 / 15 / 12) ----

    @Test void targetReachedIsDerivedFromReps() throws Exception {
        mark(session, planExercise(0, 2), false, 40, 15);
        assertTrue(exerciseOf(0, 2).get("result").get("targetMet").asBoolean());
    }

    @Test void healthWellAboveTargetRaisesAboutSevenPercent() throws Exception {
        mark(session, planExercise(0, 2), true, 40, 18);   // leg_press, Maschine in 5-kg-Stufen
        var n = next("leg_press", monday.plusWeeks(1));
        assertEquals(0, new BigDecimal("45").compareTo(n.weight()));   // 43 → 45
        assertEquals(15, n.repTarget());
    }

    @Test void healthTargetReachedRaisesOneStep() throws Exception {
        mark(session, planExercise(0, 2), true, 40, 15);
        var n = next("leg_press", monday.plusWeeks(1));
        assertEquals(0, new BigDecimal("45").compareTo(n.weight()));
        assertEquals(15, n.repTarget());
    }

    @Test void healthSlightlyBelowTargetKeepsWeight() throws Exception {
        mark(session, planExercise(0, 2), true, 40, 13);
        var n = next("leg_press", monday.plusWeeks(1));
        assertEquals(0, new BigDecimal("40").compareTo(n.weight()));
        assertEquals(15, n.repTarget());
    }

    @Test void healthClearlyBelowTargetGoesOneStepDown() throws Exception {
        mark(session, planExercise(0, 2), true, 40, 10);
        var n = next("leg_press", monday.plusWeeks(1));
        assertEquals(0, new BigDecimal("35").compareTo(n.weight()));
        assertEquals(15, n.repTarget());
    }

    @Test void longPauseStartsLighter() throws Exception {
        mark(session, planExercise(0, 2), true, 40, 13);
        var n = next("leg_press", monday.plusWeeks(4));   // 4 Wochen später
        assertEquals(0, new BigDecimal("35").compareTo(n.weight()));   // 36 → 35
        assertEquals(15, n.repTarget());
    }

    @Test void sameInputGivesSameSuggestionWithoutExtraIncrease() throws Exception {
        long e = planExercise(0, 2);
        mark(session, e, true, 40, 15);
        mark(session, e, true, 40, 15);   // doppelt gesendet
        assertEquals(1, count("SELECT COUNT(*) FROM trainingsergebnis WHERE nutzer_id = ?", user));
        var a = next("leg_press", monday.plusWeeks(1));
        var b = next("leg_press", monday.plusWeeks(1));
        assertEquals(a, b);
    }

    // ---- Fortschritt: Muskelaufbau 3 × 10 (Grenzen 12 / 10 / 8) ----

    @Test void muscleGainWellAboveTargetRaisesAboutSevenPercent() throws Exception {
        jdbc.update("UPDATE profil SET ziel = 'MUSCLE_GAIN' WHERE nutzer_id = ?", user);
        mark(session, exercise, true, 10, 12);   // Kurzhantel 10 kg × 1,075 → 10,75 → 11 kg
        var n = next("dumbbell_bench_press", monday.plusWeeks(1));
        assertEquals(0, new BigDecimal("11").compareTo(n.weight()));
        assertEquals(10, n.repTarget());
    }

    @Test void muscleGainEightOrNineKeepsWeight() throws Exception {
        jdbc.update("UPDATE profil SET ziel = 'MUSCLE_GAIN' WHERE nutzer_id = ?", user);
        mark(session, exercise, true, 10, 9);
        var n = next("dumbbell_bench_press", monday.plusWeeks(1));
        assertEquals(0, new BigDecimal("10").compareTo(n.weight()));
        assertEquals(10, n.repTarget());
    }

    @Test void muscleGainBelowEightGoesOneStepDown() throws Exception {
        jdbc.update("UPDATE profil SET ziel = 'MUSCLE_GAIN' WHERE nutzer_id = ?", user);
        mark(session, exercise, true, 10, 6);
        var n = next("dumbbell_bench_press", monday.plusWeeks(1));
        assertEquals(0, new BigDecimal("9").compareTo(n.weight()));
        assertEquals(10, n.repTarget());
    }

    // ---- Körpergewicht: Varianten ----

    @Test void bodyweightWellAboveTargetMovesToHarderVariant() throws Exception {
        mark(session, planExercise(0, 4), true, null, 18);   // push_up
        var n = next("knee_push_up", monday.plusWeeks(1));   // Kette ab der Wurzel
        assertEquals("decline_push_up", n.entry().id());
        assertNull(n.weight());
        assertEquals(15, n.repTarget());
    }

    @Test void bodyweightClearlyBelowTargetMovesToEasierVariant() throws Exception {
        mark(session, planExercise(0, 4), true, null, 5);    // push_up
        var n = next("knee_push_up", monday.plusWeeks(1));
        assertEquals("knee_push_up", n.entry().id());
        assertEquals(15, n.repTarget());
    }

    @Test void bodyweightAtTargetAddsOneRepetition() throws Exception {
        mark(session, planExercise(0, 4), true, null, 16);
        var n = next("knee_push_up", monday.plusWeeks(1));
        assertEquals("push_up", n.entry().id());
        assertEquals(17, n.repTarget());
    }

    // ---- Letztes und bestes Ergebnis ----

    @Test void lastAndBestAreKeptSeparately() throws Exception {
        mark(session, planExercise(0, 2), true, 50, 10);        // Mo: 50 × 10 → 66,7
        day(monday.plusDays(2));
        long b = sessionId(1);
        mark(b, planExercise(1, 2), true, 45, 12);              // Mi: 45 × 12 → 63,0
        var e = exerciseOf(1, 2);
        assertEquals(45.0, e.get("last").get("weight").asDouble());
        assertEquals(50.0, e.get("best").get("weight").asDouble());
        assertEquals(10, e.get("best").get("reps").asInt());
        // Korrektur am Mittwoch: 50 × 12 ist besser → neue Bestleistung
        mark(b, planExercise(1, 2), true, 50, 12);
        e = exerciseOf(1, 2);
        assertEquals(12, e.get("best").get("reps").asInt());
        // Verlauf bleibt erhalten, ein Ergebnis pro Training
        assertEquals(2, count("SELECT COUNT(*) FROM trainingsergebnis WHERE nutzer_id = ?", user));
        var records = json.readTree(mvc.perform(get("/records").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, records.size());
        assertEquals("Leg Press", records.get(0).get("name").asText());
        assertEquals(2, records.get(0).get("trainings").asInt());   // zwei Trainings mit Ergebnis
    }

    @Test void equalComparisonValueKeepsEarlierBest() throws Exception {
        mark(session, planExercise(0, 2), true, 60, 0 + 30);    // 60 × 60 = 3600
        day(monday.plusDays(2));
        mark(sessionId(1), planExercise(1, 2), true, 90, 10);   // 90 × 40 = 3600
        var e = exerciseOf(1, 2);
        assertEquals(60.0, e.get("best").get("weight").asDouble());
        assertEquals(90.0, e.get("last").get("weight").asDouble());
        // Schwerster Satz getrennt vom Vergleichswert: 90 kg
        var records = json.readTree(mvc.perform(get("/records").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(60.0, records.get(0).get("best").get("weight").asDouble());
        assertEquals(90.0, records.get(0).get("heaviest").get("weight").asDouble());
        assertEquals(10, records.get(0).get("heaviest").get("reps").asInt());
    }

    // ---- Verlauf für die Startseite ----

    @Test void progressListsWeeksStreakAndStrength() throws Exception {
        mark(session, planExercise(0, 2), true, 50, 10);        // Mo: leg_press 50 × 10 → 66,7
        day(monday.plusDays(2));
        mark(sessionId(1), planExercise(1, 2), true, 45, 12);   // Mi: leg_press 45 × 12 → 63,0
        // Ein Ergebnis aus der Vorwoche (ohne Plan in dieser Woche), direkt gespeichert
        jdbc.update("""
                INSERT INTO trainingsergebnis (nutzer_id, uebung_id, plan_uebung_id, trainingsdatum, gewicht_kg,
                    wiederholungen, vorgabe_geschafft, obergrenze_alle_saetze, erstellt_am, aktualisiert_am)
                VALUES (?, 'leg_press', ?, ?, 40, 10, true, false, now(), now())""",
                user, planExercise(2, 0), monday.minusWeeks(1));

        var body = json.readTree(mvc.perform(get("/records/progress?weeks=4").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var weeks = body.get("weeks");
        assertEquals(4, weeks.size());
        assertEquals(monday.toString(), weeks.get(3).get("weekStart").asText());
        assertEquals(3, weeks.get(3).get("planned").asInt());
        assertEquals(2, weeks.get(3).get("trained").asInt());   // Mo und Mi
        assertEquals(0, weeks.get(2).get("planned").asInt());
        assertEquals(1, weeks.get(2).get("trained").asInt());
        assertEquals(0, body.get("streak").asInt());              // laufende Woche noch nicht voll
        var dates = new java.util.ArrayList<String>();
        body.get("trainedDates").forEach(d -> dates.add(d.asText()));
        assertEquals(java.util.List.of(monday.minusWeeks(1).toString(), monday.toString(), monday.plusDays(2).toString()), dates);
        var legs = new java.util.HashMap<String, JsonNode>();
        body.get("muscleSets").forEach(m -> legs.put(m.get("category").asText(), m));
        assertEquals(6, legs.size());
        assertTrue(legs.get("legs").get("planned").asInt() > 0);
        assertTrue(legs.get("legs").get("done").asInt() > 0);     // zwei Leg-Press-Einträge, von Hand
        assertTrue(legs.get("legs").get("done").asInt() <= legs.get("legs").get("planned").asInt());

        var strength = body.get("strength");
        assertEquals(1, strength.size());                         // nur leg_press mit Gewicht in zwei Wochen
        assertEquals("Leg Press", strength.get(0).get("name").asText());
        var points = strength.get(0).get("points");
        assertEquals(53.3, points.get(0).get("value").asDouble(), 0.001);
        assertEquals(66.7, points.get(1).get("value").asDouble(), 0.001);   // bester Satz der Woche

        // Grenzen: höchstens 26 Wochen
        var many = json.readTree(mvc.perform(get("/records/progress?weeks=99").header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString());
        assertEquals(26, many.get("weeks").size());
        mvc.perform(get("/records/progress")).andExpect(status().isBadRequest());   // ohne Token wie überall
    }

    @Test void streakCountsBeyondTheChartWindowAndMatchesLongestStreak() throws Exception {
        // 14 volle Wochen vor der laufenden: je 1 geplante Einheit, 1 Trainingstag
        for (int i = 1; i <= 14; i++) {
            LocalDate week = monday.minusWeeks(i);
            Long plan = jdbc.queryForObject("""
                    INSERT INTO trainingsplan (nutzer_id, wochen_start, wochen_ende, erstellt_am)
                    VALUES (?, ?, ?, now()) RETURNING id""", Long.class, user, week, week.plusDays(6));
            Long unit = jdbc.queryForObject("""
                    INSERT INTO einheit (plan_id, label, position_nr, datum) VALUES (?, 'A', 1, ?) RETURNING id""",
                    Long.class, plan, week);
            Long ex = jdbc.queryForObject("""
                    INSERT INTO plan_uebung (einheit_id, position_nr, exercise_id, koerperteil, saetze, wiederholungen)
                    VALUES (?, 1, 'leg_press', 'legs', 3, '8-12') RETURNING id""", Long.class, unit);
            jdbc.update("""
                    INSERT INTO trainingsergebnis (nutzer_id, uebung_id, plan_uebung_id, trainingsdatum, gewicht_kg,
                        wiederholungen, vorgabe_geschafft, obergrenze_alle_saetze, erstellt_am, aktualisiert_am)
                    VALUES (?, 'leg_press', ?, ?, 40, 10, true, false, now(), now())""", user, ex, week);
        }
        var progress = json.readTree(mvc.perform(get("/records/progress?weeks=4").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(14, progress.get("streak").asInt());          // nicht auf die 4 gezeigten Wochen begrenzt
        var summary = json.readTree(mvc.perform(get("/records/summary").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertTrue(summary.get("longestStreak").asInt() >= progress.get("streak").asInt());   // Profil nie unter Start
    }

    // ---- Übungsstatistik und Kalorien (Schätzung) ----

    @Test void sessionShowsPreviousResultAndCalorieEstimate() throws Exception {
        mark(session, planExercise(0, 2), true, 50, 10);        // Mo: leg_press 50 × 10
        var monday0 = exerciseOf(0, 2);
        assertTrue(monday0.get("previous").isNull());            // erstes Mal
        // 5,0 MET × 78,5 kg × 2 × (10 × 3 s + 90 s) = 26 kcal
        assertEquals(26, monday0.get("kcal").asInt());
        day(monday.plusDays(2));
        var before = exerciseOf(1, 2);
        assertEquals(50.0, before.get("previous").get("weight").asDouble());
        assertTrue(before.get("kcal").isNull());                  // noch kein Ergebnis
        mark(sessionId(1), planExercise(1, 2), true, 45, 12);   // Mi: leg_press 45 × 12
        var after = exerciseOf(1, 2);
        assertEquals(10, after.get("previous").get("reps").asInt());   // Mo bleibt „Letztes Mal“
        assertEquals(27, after.get("kcal").asInt());
        assertTrue(exerciseOf(0, 2).get("previous").isNull());  // Mo sieht das spätere Mi-Ergebnis nicht

        var history = json.readTree(mvc.perform(get("/records/history/leg_press?weeks=4")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals("Leg Press", history.get("name").asText());
        assertEquals(2, history.get("trainings").asInt());
        var points = history.get("points");
        assertEquals(2, points.size());
        assertEquals(66.7, points.get(0).get("value").asDouble(), 0.001);
        assertEquals(2, points.get(0).get("sets").asInt());
        assertEquals(26, points.get(0).get("kcal").asInt());
        assertEquals(50.0, history.get("best").get("weight").asDouble());

        var days = json.readTree(mvc.perform(get("/records/calories?days=7")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(7, days.size());
        assertEquals(monday.plusDays(2).toString(), days.get(6).get("date").asText());
        assertEquals(27, days.get(6).get("kcal").asInt());
        assertEquals(26, days.get(4).get("kcal").asInt());
        assertEquals(0, days.get(5).get("kcal").asInt());
        assertEquals(1, days.get(4).get("exercises").asInt());
        mvc.perform(get("/records/calories")).andExpect(status().isBadRequest());
    }

    // ---- Einzelne Sätze ----

    JsonNode markSets(long s, long e, List<Map<String, Object>> sets) throws Exception {
        var body = new LinkedHashMap<String, Object>();
        body.put("sessionId", s);
        body.put("planExerciseId", e);
        body.put("done", true);
        body.put("sets", sets);
        return postMark(body);
    }

    static Map<String, Object> set(Object weight, int reps) {
        var m = new LinkedHashMap<String, Object>();
        m.put("weight", weight);
        m.put("reps", reps);
        return m;
    }

    @Test void singleSetsStoreBestSetAndCountForCaloriesRecordsAndVolume() throws Exception {
        long e = planExercise(0, 2);   // leg_press, 2 Sätze geplant
        // erst falsch, dann korrigiert: alte Sätze werden ersetzt, keine Dubletten
        markSets(session, e, List.of(set(40, 10), set(40, 10)));
        var result = markSets(session, e, List.of(set(50, 10), set(55, 8), set(57.5, 5)));
        // bester Satz nach Gewicht × (1 + Wdh ÷ 30): 55 × 8 (2090) vor 57,5 × 5 (2012,5) und 50 × 10 (2000)
        assertEquals(55.0, result.get("weight").asDouble());
        assertEquals(8, result.get("reps").asInt());
        assertEquals(3, count("SELECT COUNT(*) FROM trainingssatz s JOIN trainingsergebnis r ON r.id = s.ergebnis_id "
                + "WHERE r.plan_uebung_id = ?", e));

        var ex = exerciseOf(0, 2);
        assertEquals(3, ex.get("result").get("sets").size());
        assertEquals(57.5, ex.get("result").get("sets").get(2).get("weight").asDouble());
        assertEquals(3, ex.get("result").get("sets").get(2).get("number").asInt());
        assertEquals(55.0, ex.get("best").get("weight").asDouble());
        // 5,0 MET × 78,5 kg × (23 Wdh × 3 s + 3 × 90 s) = 37 kcal (statt Plan 2 Sätze × bester Satz)
        assertEquals(37, ex.get("kcal").asInt());

        var history = json.readTree(mvc.perform(get("/records/history/leg_press?weeks=4")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var point = history.get("points").get(0);
        assertEquals(3, point.get("sets").asInt());
        assertEquals(3, point.get("loggedSets").size());
        assertEquals(37, point.get("kcal").asInt());
        assertEquals(69.7, point.get("value").asDouble(), 0.001);   // 55 × (1 + 8 ÷ 30)

        var days = json.readTree(mvc.perform(get("/records/calories?days=1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(37, days.get(0).get("kcal").asInt());

        // Volumen = Summe Gewicht × Wdh. je Satz: 500 + 440 + 287,5
        assertEquals(1228, summary().get("volumeKg").asInt());

        // Schwerster Satz kann ein anderer als der beste sein
        var records = json.readTree(mvc.perform(get("/records").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode leg = null;
        for (var r : records) if (r.get("exerciseId").asText().equals("leg_press")) leg = r;
        assertNotNull(leg);
        assertEquals(57.5, leg.get("heaviest").get("weight").asDouble());
        assertEquals(55.0, leg.get("best").get("weight").asDouble());
        assertEquals(1, leg.get("trainings").asInt());

        // Wechsel auf „nur bester Satz“: Sätze werden entfernt, Kalorien wieder nach Plan
        mark(session, e, true, 50, 10);
        assertEquals(0, count("SELECT COUNT(*) FROM trainingssatz"
                + " s JOIN trainingsergebnis r ON r.id = s.ergebnis_id WHERE r.plan_uebung_id = ?", e));
        ex = exerciseOf(0, 2);
        assertEquals(0, ex.get("result").get("sets").size());
        assertEquals(26, ex.get("kcal").asInt());
    }

    @Test void singleSetsForBodyweightIgnoreWeight() throws Exception {
        long e = planExercise(0, 4);   // push_up
        var result = markSets(session, e, List.of(set(20, 12), set(null, 15), set(null, 9)));
        assertTrue(result.get("weight").isNull());
        assertEquals(15, result.get("reps").asInt());
        var sets = exerciseOf(0, 4).get("result").get("sets");
        assertEquals(3, sets.size());
        assertTrue(sets.get(0).get("weight").isNull());
    }

    @Test void invalidSetsDoNotWrite() throws Exception {
        long e = planExercise(0, 2);
        for (var bad : List.of(List.of(set(50, 10), set(null, 8)), List.of(set(50, 0)),
                java.util.Collections.nCopies(21, set(50, 10)))) {
            var body = new LinkedHashMap<String, Object>();
            body.put("sessionId", session);
            body.put("planExerciseId", e);
            body.put("sets", bad);
            mvc.perform(post("/marks").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(0, count("SELECT COUNT(*) FROM trainingsergebnis WHERE plan_uebung_id = ?", e));
        assertEquals(0, count("SELECT COUNT(*) FROM markierung WHERE plan_uebung_id = ?", e));
    }

    // ---- Alternative ----

    @Test void alternativesHaveSameMuscleGroupAndSwapRecalculates() throws Exception {
        long e = planExercise(0, 2);   // leg_press (quads)
        var list = json.readTree(mvc.perform(get("/plans/exercises/" + e + "/alternatives")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertTrue(list.size() > 0);
        for (var a : list) assertEquals("quads", a.get("muscleGroup").asText());
        String target = list.get(0).get("exerciseId").asText();
        mvc.perform(post("/plans/exercises/" + e + "/swap").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("exerciseId", target))))
                .andExpect(status().isOk());
        var swapped = exerciseOf(0, 2);
        assertEquals(target, swapped.get("exerciseId").asText());
        assertEquals(15, swapped.get("repTarget").asInt());
        // Fremde Muskelgruppe wird abgelehnt
        mvc.perform(post("/plans/exercises/" + e + "/swap").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("exerciseId", "lat_pulldown"))))
                .andExpect(jsonPath("$.message").value("Exercise is not a valid alternative."));
    }

    // ---- Katalog ----

    JsonNode catalogItem(String id) throws Exception {
        var list = json.readTree(mvc.perform(get("/catalog").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(catalog.all().size(), list.size());
        for (var item : list) if (item.get("exerciseId").asText().equals(id)) return item;
        throw new AssertionError("missing " + id);
    }

    @Test void catalogShowsPersonalDataAndTodaysSlot() throws Exception {
        var goblet = catalogItem("goblet_squat");
        assertEquals("quads", goblet.get("muscleGroup").asText());
        assertTrue(goblet.get("fits").asBoolean());
        assertTrue(goblet.get("weight").isNumber());
        assertEquals("leg_press", goblet.get("today").get("exerciseId").asText());
        assertFalse(goblet.get("inToday").asBoolean());
        assertTrue(goblet.get("instructions").isArray());

        var bench = catalogItem("dumbbell_bench_press");
        assertTrue(bench.get("inToday").asBoolean());
        assertTrue(bench.get("today").isNull());
        // Fortgeschrittenen-Übung passt nicht zu einem Anfängerprofil: kein Vorschlag, kein Tausch
        var barbell = catalogItem("barbell_bench_press");
        assertFalse(barbell.get("fits").asBoolean());
        assertTrue(barbell.get("weight").isNull());
        assertTrue(barbell.get("today").isNull());
    }

    @Test void useTodayReplacesOpenExerciseOfSameMuscleGroup() throws Exception {
        mvc.perform(post("/catalog/goblet_squat/use-today").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("Added to today's training instead of Leg Press."));
        assertEquals("goblet_squat", exerciseOf(0, 2).get("exerciseId").asText());
        assertTrue(catalogItem("goblet_squat").get("inToday").asBoolean());

        mvc.perform(post("/catalog/goblet_squat/use-today").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("Exercise is already in today's training."));
        // Übung mit Eintrag wird nicht ersetzt
        mark(session, planExercise(0, 2), true, 10, 12);
        mvc.perform(post("/catalog/leg_extension/use-today").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("Today's training has no open exercise of this muscle group."));
        day(monday.plusDays(1));
        mvc.perform(post("/catalog/leg_extension/use-today").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("There is no training today."));
    }

    // ---- Lieblingsübungen ----

    @Test void favoriteIsShownInPlanAndListedFirstInAlternatives() throws Exception {
        long e = planExercise(0, 2);   // leg_press (quads)
        var before = json.readTree(mvc.perform(get("/plans/exercises/" + e + "/alternatives")
                        .header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString());
        assertTrue(before.size() > 1);
        String last = before.get(before.size() - 1).get("exerciseId").asText();
        mvc.perform(put("/favorites/" + last).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("Favorite saved."));
        mvc.perform(put("/favorites/leg_press").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mvc.perform(put("/favorites/leg_press").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());   // doppelt ist kein Fehler

        assertTrue(exerciseOf(0, 2).get("favorite").asBoolean());
        var after = json.readTree(mvc.perform(get("/plans/exercises/" + e + "/alternatives")
                        .header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString());
        assertEquals(last, after.get(0).get("exerciseId").asText());
        assertTrue(after.get(0).get("favorite").asBoolean());
        assertFalse(after.get(1).get("favorite").asBoolean());

        mvc.perform(get("/favorites").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(delete("/favorites/leg_press").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("Favorite removed."));
        assertFalse(exerciseOf(0, 2).get("favorite").asBoolean());
        mvc.perform(put("/favorites/unknown_exercise").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("Exercise not found."));
    }

    @Test void swapIsRejectedAfterAResultWasEntered() throws Exception {
        mark(session, exercise, true, 4, 10);
        mvc.perform(post("/plans/exercises/" + exercise + "/swap").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("exerciseId", "chest_press_machine"))))
                .andExpect(jsonPath("$.message").value("Exercise already has a result."));
    }

    // ---- Eigene Übungen hinzufügen (Plus-Knopf) ----

    void addExercise(long sessionId, String exerciseId, String expectedMessage) throws Exception {
        mvc.perform(post("/plans/sessions/" + sessionId + "/exercises")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("exerciseId", exerciseId))))
                .andExpect(jsonPath("$.message").value(expectedMessage));
    }

    @Test void userCanAddAndRemoveAnExtraExercise() throws Exception {
        addExercise(session, "goblet_squat", "Exercise added.");
        var added = exerciseOf(0, 5);
        assertEquals("goblet_squat", added.get("exerciseId").asText());
        assertTrue(added.get("extra").asBoolean());
        assertEquals(2, added.get("sets").asInt());
        assertFalse(exerciseOf(0, 0).get("extra").asBoolean());
        assertEquals(6, read().get("sessions").get(0).get("exercises").size());

        // Doppelt und unbekannt werden abgelehnt, Planübungen lassen sich nicht entfernen
        addExercise(session, "goblet_squat", "Exercise is already in this training.");
        addExercise(session, "unknown_exercise", "Exercise not found.");
        mvc.perform(delete("/plans/exercises/" + exercise).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("Only added exercises can be removed."));

        mvc.perform(delete("/plans/exercises/" + added.get("planExerciseId").asLong())
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("Exercise removed."));
        assertEquals(5, read().get("sessions").get(0).get("exercises").size());
    }

    @Test void extraExerciseCannotBeRemovedAfterAResultAndSessionHasAMaximum() throws Exception {
        addExercise(session, "goblet_squat", "Exercise added.");
        long extra = exerciseOf(0, 5).get("planExerciseId").asLong();
        mark(session, extra, true, 4, 12);
        mvc.perform(delete("/plans/exercises/" + extra).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.message").value("Exercise already has a result."));

        // Eine fremde Einheit gibt es für diesen Nutzer nicht
        addExercise(Long.MAX_VALUE, "crunch", "Session not found.");
    }

    // ---- Wochenwechsel mit neuem Plan ----

    @Test void nextWeekIsGeneratedFromCatalogWithSuggestionsFromResults() throws Exception {
        mark(session, planExercise(0, 2), true, 40, 15, true);
        day(monday.plusWeeks(1));
        var next = read();
        assertNotEquals(plan, next.get("planId").asLong());
        for (var s : next.get("sessions")) {
            assertEquals(5, s.get("exercises").size());
            for (var e : s.get("exercises")) {
                assertFalse(e.get("name").isNull());
                if (e.get("exerciseId").asText().equals("leg_press"))
                    assertEquals(45.0, e.get("weight").asDouble());
            }
        }
    }
    // ---- Parallelität ----

    @Test void concurrentRolloverCreatesOneSuccessor() throws Exception {
        day(monday.plusWeeks(1));
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> weekChange.update(user));
            var b = pool.submit(() -> weekChange.update(user));
            a.get(20, TimeUnit.SECONDS);
            b.get(20, TimeUnit.SECONDS);
            assertEquals(2, count("SELECT COUNT(*) FROM trainingsplan WHERE nutzer_id = ?", user));
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    @Test void concurrentCorrectionsProduceOneMark() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var r =new MarkRequest(session, exercise, false);
            var a = pool.submit(() -> marks.save(user, r).id());
            var b = pool.submit(() -> marks.save(user, r).id());
            assertEquals(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    // ---- Status ----

    @Test void failedAndMixedStatusesAreDerivedFromAllFiveMarks() throws Exception {
        for (var e : read().get("sessions").get(0).get("exercises"))
            mark(session, e.get("planExerciseId").asLong(), false);
        assertEquals("FAILED", read().get("sessions").get(0).get("status").asText());
        mark(session, exercise, true, 3, 10);
        assertEquals("PARTIAL", read().get("sessions").get(0).get("status").asText());
    }
}