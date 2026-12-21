package de.bebetter.backend;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
// KI-Log Nr. 18
class AdminIntegrationTest extends Sprint5Support {

    static final String FRONTEND = "http://localhost:5173";

    MockHttpSession session(String bearer) throws Exception {
        return (MockHttpSession) mvc.perform(post("/admin/sso").header("Origin", FRONTEND)
                        .param("token", bearer))
                .andExpect(redirectedUrl("/admin/overview"))
                .andReturn().getRequest().getSession(false);
    }

    @Test void normalUserCannotReadApiOrStartAdminSession() throws Exception {
        call(get("/admin/users"), token, null).andExpect(status().isBadRequest());
        call(get("/admin/stats"), token, null)
                .andExpect(jsonPath("$.message").value("Access denied."));
        mvc.perform(get("/admin/accounts").header("Authorization", "Bearer " + token))
                .andExpect(redirectedUrl(FRONTEND + "/login"));
        mvc.perform(post("/admin/sso").header("Origin", FRONTEND).param("token", token))
                .andExpect(status().isForbidden());
    }

    @Test void ssoRequiresTrustedOrigin() throws Exception {
        var admin = adminToken();
        mvc.perform(post("/admin/sso").param("token", admin)).andExpect(status().isForbidden());
        mvc.perform(post("/admin/sso").header("Origin", "https://other.example.org")
                .param("token", admin)).andExpect(status().isForbidden());
    }

    @Test void ssoReplacesOldSessionAndConsumesBearer() throws Exception {
        var admin = adminToken();
        var old = new MockHttpSession();
        var oldId = old.getId();
        var result = mvc.perform(post("/admin/sso").session(old).header("Origin", FRONTEND)
                        .param("token", admin))
                .andExpect(redirectedUrl("/admin/overview")).andReturn();
        var fresh = (MockHttpSession) result.getRequest().getSession(false);
        assertTrue(old.isInvalid());
        assertNotEquals(oldId, fresh.getId());
        mvc.perform(get("/admin/overview").session(fresh)).andExpect(status().isOk());
        // Übergabe-Token ist verbraucht; Session allein autorisiert keine JSON-API
        call(get("/admin/stats"), admin, null).andExpect(jsonPath("$.message").value("Token is wrong."));
        mvc.perform(get("/admin/stats").session(fresh)).andExpect(status().isBadRequest());
    }

    @Test void accountsPageTogglesWeekSimulationWithCsrf() throws Exception {
        var s = session(adminToken());
        var html = mvc.perform(get("/admin/accounts").session(s))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Week simulation"));
        var matcher = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        assertTrue(matcher.find(), html);
        mvc.perform(post("/admin/accounts/" + user + "/simulation").session(s).param("enabled", "true"))
                .andExpect(status().isForbidden());
        assertFalse(users.findById(user).orElseThrow().isCanSimulate());
        mvc.perform(post("/admin/accounts/" + user + "/simulation").session(s)
                        .param("enabled", "true").param("_csrf", matcher.group(1)))
                .andExpect(redirectedUrl("/admin/accounts"));
        assertTrue(users.findById(user).orElseThrow().isCanSimulate());
    }

    @Test void renderedDeleteFormHasCsrfAndGetDoesNotDelete() throws Exception {
        var s = session(adminToken());
        var html = mvc.perform(get("/admin/accounts/" + user + "/delete").session(s))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var matcher = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        assertTrue(matcher.find(), html);
        assertTrue(users.existsById(user));
        mvc.perform(post("/admin/accounts/" + user + "/delete").session(s))
                .andExpect(status().isForbidden());
        assertTrue(users.existsById(user));
        mvc.perform(post("/admin/accounts/" + user + "/delete").session(s).param("_csrf", "wrong"))
                .andExpect(status().isForbidden());
        assertTrue(users.existsById(user));
        mvc.perform(post("/admin/accounts/" + user + "/delete").session(s)
                        .param("_csrf", matcher.group(1)))
                .andExpect(redirectedUrl("/admin/accounts"));
        assertFalse(users.existsById(user));
    }

    @Test void deleteCascadesAndOldUserTokenIsRejected() throws Exception {
        result(call(post("/marks"), token, Map.of("sessionId", session,
                "planExerciseId", exercise, "done", true, "weight", 4, "reps", 10)));
        List<Long> exercises = jdbc.queryForList("SELECT u.id FROM plan_uebung u JOIN einheit e "
                + "ON e.id = u.einheit_id WHERE e.plan_id = ?", Long.class, plan);
        List<Long> sessions = jdbc.queryForList("SELECT id FROM einheit WHERE plan_id = ?",
                Long.class, plan);
        String admin = adminToken();
        call(delete("/admin/users/" + user), admin, null).andExpect(status().isOk());
        assertFalse(users.existsById(user));
        assertFalse(profiles.existsById(user));
        assertFalse(plans.existsById(plan));
        for (Long id : sessions)
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM einheit WHERE id = ?",
                    Integer.class, id));
        for (Long id : exercises) {
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM plan_uebung WHERE id = ?",
                    Integer.class, id));
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM markierung WHERE plan_uebung_id = ?", Integer.class, id));
        }
        call(get("/profile"), token, null).andExpect(jsonPath("$.message").value("Token is wrong."));
    }

    @Test void adminAndUnknownIdCannotBeDeleted() throws Exception {
        var admin = adminToken();
        long id = cleanup.getLast();
        call(delete("/admin/users/" + id), admin, null)
                .andExpect(jsonPath("$.message").value("Admin cannot be deleted."));
        assertTrue(users.existsById(id));
        call(delete("/admin/users/9223372036854775807"), admin, null)
                .andExpect(jsonPath("$.message").value("User not found."));
    }

    @Test void statisticsExcludeAutomaticOldAndFutureMarks() throws Exception {
        var admin = adminToken();
        var before = result(call(get("/admin/stats"), admin, null));
        List<Long> ids = jdbc.queryForList(
                "SELECT id FROM plan_uebung WHERE einheit_id = ? ORDER BY position_nr", Long.class, session);
        // zählt: heute, vor 6 Tagen | zählt nicht: vor 7 Tagen, automatisch, morgen
        var dates = List.of(monday, monday.minusDays(6), monday.minusDays(7), monday, monday.plusDays(1));
        for (int i = 0; i < 5; i++) {
            jdbc.update("INSERT INTO markierung "
                            + "(plan_uebung_id, datum, geschafft, wiederholungen, automatisch, erstellt_am) "
                            + "VALUES (?, ?, false, 0, ?, ?)",
                    ids.get(i), dates.get(i), i == 3, Timestamp.from(time.now().toInstant()));
        }
        var after = result(call(get("/admin/stats"), admin, null));
        assertEquals(before.get("marksLastSevenDays").asLong() + 2,
                after.get("marksLastSevenDays").asLong());
        assertEquals(jdbc.queryForObject("SELECT COUNT(*) FROM nutzer WHERE rolle = 'USER'", Long.class),
                after.get("users").asLong());
        assertEquals(plans.count(), after.get("plans").asLong());
    }

    @org.springframework.beans.factory.annotation.Autowired
    de.bebetter.backend.service.DashboardService dashboard;

    @Test void dashboardCountsActiveUsersSessionsAndShowsNutritionHint() throws Exception {
        var before = dashboard.dashboard();
        List<Long> ids = jdbc.queryForList(
                "SELECT id FROM plan_uebung WHERE einheit_id = ? ORDER BY position_nr", Long.class, session);
        // zählt: von Hand geschafft heute | zählt nicht: automatisch, nicht geschafft
        boolean[][] rows = {{true, false}, {true, true}, {false, false}};
        for (int i = 0; i < rows.length; i++) {
            jdbc.update("INSERT INTO markierung "
                            + "(plan_uebung_id, datum, geschafft, wiederholungen, automatisch, erstellt_am) "
                            + "VALUES (?, ?, ?, 5, ?, ?)",
                    ids.get(i), monday, rows[i][0], rows[i][1], Timestamp.from(time.now().toInstant()));
        }
        var after = dashboard.dashboard();
        assertEquals(before.activeSevenDays() + 1, after.activeSevenDays());
        assertEquals(before.activeThirtyDays() + 1, after.activeThirtyDays());
        assertEquals(DashboardServiceDays(), after.sessionsPerDay().size());
        assertEquals(before.users(), after.users());

        var s = session(adminToken());
        String html = mvc.perform(get("/admin/overview").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Trainings per day"), html);
        assertTrue(html.contains("AI usage"), html);
    }

    private static int DashboardServiceDays() {
        return de.bebetter.backend.service.DashboardService.CHART_DAYS;
    }

    @Test void nutritionAdminKeyMatchesTheNutritionServiceFormula() throws Exception {
        var m = de.bebetter.backend.service.NutritionAdminClient.class.getDeclaredMethod("key", String.class);
        m.setAccessible(true);
        assertEquals("41cea3193da1582a405470b6c73ae1d5814d531acb48fa35a1fcf19f52192eb3",
                m.invoke(null, "test-only-secret-at-least-thirty-two-bytes-long"));
    }

    @Test void statusPageShowsDatabaseAndNutritionServiceWithoutSecrets() throws Exception {
        var s = session(adminToken());
        String html = mvc.perform(get("/admin/status").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("System status"), html);
        assertTrue(html.contains("Database"), html);
        assertTrue(html.contains("Nutrition service"), html);
        assertTrue(html.contains("Spring Boot"), html);
        assertFalse(html.contains("test-only-secret"), html);
        assertFalse(html.contains("st.dbMillis"), html);
        assertTrue(html.matches("(?s).*Memory.*\\d+ of \\d+ MB.*"), html);
        // ohne Anmeldung kein Zugriff
        mvc.perform(get("/admin/status")).andExpect(redirectedUrl(FRONTEND + "/login"));
    }

    @org.springframework.beans.factory.annotation.Autowired
    de.bebetter.backend.catalog.ExerciseCatalog exerciseCatalog;

    private String csrfFrom(String html) {
        var m = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        assertTrue(m.find(), html);
        return m.group(1);
    }

    @Test void catalogCanBeListedCreatedChangedAndHiddenWithoutBreakingPlans() throws Exception {
        var s = session(adminToken());
        var csrf = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf();
        String list = mvc.perform(get("/admin/catalog").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(list.contains("Exercise catalog") && list.contains("Goblet Squat"), list);
        assertTrue(mvc.perform(get("/admin/catalog").session(s).param("q", "goblet")).andReturn().getResponse()
                .getContentAsString().contains("Goblet Squat"));

        // Neue Übung: ungültige Kombination wird mit Hinweis abgelehnt, nichts gespeichert
        mvc.perform(post("/admin/catalog").session(s).with(csrf).param("name", "Test Curl")
                        .param("group", "biceps").param("equipment", "BODYWEIGHT").param("loadType", "TOTAL")
                        .param("startFactor", "0.1").param("goals", "HEALTH"))
                .andExpect(status().isOk()).andExpect(result ->
                        assertTrue(result.getResponse().getContentAsString().contains("does not fit")));
        assertEquals(0, jdbc.queryForObject("select count(*) from uebung where id = 'test_curl'", Integer.class));

        mvc.perform(post("/admin/catalog").session(s).with(csrf).param("name", "Test Curl")
                        .param("group", "biceps").param("equipment", "DUMBBELL").param("loadType", "PER_HAND")
                        .param("startFactor", "0,06").param("goals", "MUSCLE_GAIN").param("goals", "HEALTH")
                        .param("mediaSearch", "dumbbell curl"))
                .andExpect(redirectedUrl("/admin/catalog/test_curl"));
        try {
            assertTrue(exerciseCatalog.find("test_curl").isPresent());
            assertEquals("DUMBBELL", jdbc.queryForObject("select gewichtsstufen from uebung where id='test_curl'", String.class));
            // doppelter Name
            mvc.perform(post("/admin/catalog").session(s).with(csrf).param("name", "Test Curl")
                            .param("group", "biceps").param("equipment", "DUMBBELL").param("loadType", "PER_HAND")
                            .param("startFactor", "0.06").param("goals", "HEALTH"))
                    .andExpect(status().isOk()).andExpect(result ->
                            assertTrue(result.getResponse().getContentAsString().contains("already exists")));

            // ändern
            mvc.perform(post("/admin/catalog/test_curl").session(s).with(csrf).param("name", "Test Curl 2")
                            .param("group", "biceps").param("equipment", "DUMBBELL").param("loadType", "PER_HAND")
                            .param("startFactor", "0.07").param("goals", "HEALTH").param("advancedOnly", "true"))
                    .andExpect(redirectedUrl("/admin/catalog/test_curl"));
            assertEquals("Test Curl 2", exerciseCatalog.find("test_curl").orElseThrow().name());
            assertTrue(exerciseCatalog.find("test_curl").orElseThrow().advancedOnly());

            // ausblenden: nicht mehr in Kandidaten, aber noch auffindbar
            mvc.perform(post("/admin/catalog/test_curl/active").session(s).with(csrf).param("active", "false"))
                    .andExpect(redirectedUrl("/admin/catalog/test_curl"));
            assertTrue(exerciseCatalog.isHidden("test_curl"));
            assertTrue(exerciseCatalog.find("test_curl").isPresent());
            assertFalse(exerciseCatalog.visible().stream().anyMatch(e -> e.id().equals("test_curl")));
            mvc.perform(post("/admin/catalog/test_curl/active").session(s).with(csrf).param("active", "true"));
            assertFalse(exerciseCatalog.isHidden("test_curl"));

            // Variantenkette: Gruppe ändern geht nicht, Ausblenden betrifft die ganze Kette
            mvc.perform(post("/admin/catalog/split_squat").session(s).with(csrf).param("name", "Split Squat")
                            .param("group", "chest").param("equipment", "BODYWEIGHT").param("loadType", "BODYWEIGHT")
                            .param("goals", "HEALTH"))
                    .andExpect(status().isOk()).andExpect(result ->
                            assertTrue(result.getResponse().getContentAsString().contains("variant chain")));
            mvc.perform(post("/admin/catalog/split_squat/active").session(s).with(csrf).param("active", "false"));
            assertTrue(exerciseCatalog.isHidden("bodyweight_squat"));
            assertTrue(exerciseCatalog.isHidden("box_pistol_squat"));
            mvc.perform(post("/admin/catalog/split_squat/active").session(s).with(csrf).param("active", "true"));
            assertFalse(exerciseCatalog.isHidden("bodyweight_squat"));

            // Protokoll
            String log = mvc.perform(get("/admin/log").session(s)).andReturn().getResponse().getContentAsString();
            assertTrue(log.contains("Created exercise") && log.contains("test_curl"), log);
        } finally {
            jdbc.update("delete from uebung where id = 'test_curl'");
            jdbc.update("update uebung set aktiv = true");
            jdbc.update("delete from admin_protokoll where aktion like 'CATALOG_%'");
            exerciseCatalog.refresh();
        }
    }

    @Test void normalUserAndAnonymousCannotOpenCatalogAdmin() throws Exception {
        mvc.perform(get("/admin/catalog")).andExpect(redirectedUrl(FRONTEND + "/login"));
        mvc.perform(post("/admin/catalog/goblet_squat/active").param("active", "false"))
                .andExpect(status().is4xxClientError());
    }

    @Test void templatesEscapeNamesAndProtectAdminButton() throws Exception {
        jdbc.update("UPDATE nutzer SET name = ? WHERE id = ?", "<script>alert(1)</script>", user);
        var s = session(adminToken());
        String html = mvc.perform(get("/admin/accounts").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("&lt;script&gt;"));
        assertFalse(html.contains("<script>alert"));
        assertTrue(html.contains("Protected"));
    }

    @Test void logoutRequiresCsrfAndInvalidatesSession() throws Exception {
        var s = session(adminToken());
        mvc.perform(post("/admin/logout").session(s)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/overview").session(s)).andExpect(status().isOk());
        mvc.perform(post("/admin/logout").session(s).with(csrf()))
                .andExpect(redirectedUrl(FRONTEND + "/login?loggedOut=1"));
        assertTrue(s.isInvalid());
        mvc.perform(get("/admin/overview")).andExpect(redirectedUrl(FRONTEND + "/login"));
    }

    @Test void adminPagesUseAccountLanguageAndDesignAndCanSwitchWithCsrf() throws Exception {
        String bearer = adminToken();
        Long adminId = cleanup.get(cleanup.size() - 1);
        jdbc.update("INSERT INTO nutzer_einstellung (nutzer_id, design, sprache) VALUES (?, 'white-neon', 'de')",
                adminId);
        var s = session(bearer);
        String html = mvc.perform(get("/admin/accounts").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("data-design=\"white-neon\""), html);
        assertTrue(html.contains("Wochen simulieren"));
        assertTrue(html.contains("Dunkler Modus"));

        // Umschalten nur mit CSRF; Rücksprung nur auf Adminseiten
        mvc.perform(post("/admin/settings/design").session(s).param("design", "night-lime"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/settings/design").session(s).with(csrf())
                        .param("design", "night-lime").param("back", "/admin/accounts"))
                .andExpect(redirectedUrl("/admin/accounts"));
        mvc.perform(get("/admin/settings").session(s)).andExpect(status().isOk());
        mvc.perform(post("/admin/settings").session(s).param("design", "night-lime").param("lang", "uk"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/settings").session(s).with(csrf())
                        .param("design", "night-lime").param("lang", "uk"))
                .andExpect(redirectedUrl("/admin/settings"));
        assertEquals("uk", jdbc.queryForObject(
                "SELECT sprache FROM nutzer_einstellung WHERE nutzer_id = ?", String.class, adminId));
        mvc.perform(post("/admin/settings").session(s).with(csrf())
                        .param("design", "evil").param("lang", "xx"))
                .andExpect(redirectedUrl("/admin/settings"));
        assertEquals("uk", jdbc.queryForObject(
                "SELECT sprache FROM nutzer_einstellung WHERE nutzer_id = ?", String.class, adminId));
        mvc.perform(post("/admin/settings/design").session(s).with(csrf())
                .param("design", "unknown").param("back", "https://evil.example.org"))
                .andExpect(redirectedUrl("/admin/overview"));
        mvc.perform(post("/admin/settings/design").session(s).with(csrf())
                        .param("design", "unknown").param("back", "//evil.example.org"))
                .andExpect(redirectedUrl("/admin/overview"));
        html = mvc.perform(get("/admin/overview").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("data-design=\"night-lime\""));
        assertTrue(html.contains("lang=\"uk\""));
        assertTrue(html.contains("Огляд"));
    }

    @Test void adminPagesFollowBrowserLanguageWithoutAccountSetting() throws Exception {
        var s = session(adminToken());
        String html = mvc.perform(get("/admin/overview").session(s).header("Accept-Language", "ru-RU,ru;q=0.9"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Обзор"));
        assertTrue(html.contains("data-design=\"liquid-glass\""));
        mvc.perform(post("/admin/settings/design").with(csrf()).param("design", "night-lime"))
                .andExpect(redirectedUrl(FRONTEND + "/login"));
    }

    private org.springframework.test.web.servlet.ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/auth").contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password))));
    }

    private String csrfOf(MockHttpSession s, String path) throws Exception {
        var html = mvc.perform(get(path).session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var m = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        assertTrue(m.find(), html);
        return m.group(1);
    }

    @Test void ownerManagesSubAdminsAndEverythingIsLogged() throws Exception {
        var owner = session(adminToken());
        String email = users.findById(user).orElseThrow().getEmail();

        // Normales Konto ohne Berechtigung kommt nicht in den Adminbereich
        mvc.perform(post("/admin/sso").header("Origin", FRONTEND).param("token", token))
                .andExpect(status().isForbidden());

        // Hinzufügen: nur mit CSRF, unbekannte E-Mail und Admin-Konto werden abgelehnt
        mvc.perform(post("/admin/admins").session(owner).param("email", email)).andExpect(status().isForbidden());
        String csrf = csrfOf(owner, "/admin/admins");
        mvc.perform(post("/admin/admins").session(owner).param("_csrf", csrf).param("email", "nobody@example.org"))
                .andExpect(redirectedUrl("/admin/admins")).andExpect(flash().attribute("error", "error.noAccount"));
        mvc.perform(post("/admin/admins").session(owner).param("_csrf", csrf).param("email", email))
                .andExpect(redirectedUrl("/admin/admins")).andExpect(flash().attribute("success", "flash.subAdded"));
        mvc.perform(post("/admin/admins").session(owner).param("_csrf", csrf).param("email", email))
                .andExpect(flash().attribute("error", "error.alreadySub"));
        assertTrue(mvc.perform(get("/admin/admins").session(owner)).andReturn().getResponse()
                .getContentAsString().contains(email));

        // Sub-Admin: kommt per SSO mit seinem normalen Token herein
        var sub = session(token);
        mvc.perform(get("/admin/accounts").session(sub)).andExpect(status().isOk());
        mvc.perform(get("/admin/log").session(sub)).andExpect(status().isOk());
        // ... aber nicht auf die Sub-Admin-Verwaltung und nicht an fremde Sub-Admins
        mvc.perform(get("/admin/admins").session(sub)).andExpect(status().isForbidden());
        String subCsrf = csrfOf(sub, "/admin/accounts");
        mvc.perform(post("/admin/admins").session(sub).param("_csrf", subCsrf).param("email", email))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/accounts/" + user + "/delete").session(sub).param("_csrf", subCsrf))
                .andExpect(flash().attribute("error", "error.ownerOnly"));
        assertTrue(users.existsById(user));
        // Sub-Admin darf Simulation freigeben (wird protokolliert)
        mvc.perform(post("/admin/accounts/" + user + "/simulation").session(sub)
                        .param("_csrf", subCsrf).param("enabled", "true"))
                .andExpect(redirectedUrl("/admin/accounts"));
        // Normale JSON-API bleibt dem Haupt-Admin-Token vorbehalten
        call(get("/admin/stats"), token, null).andExpect(status().isBadRequest());

        var log = mvc.perform(get("/admin/log").session(owner)).andReturn().getResponse().getContentAsString();
        assertTrue(log.contains("Added sub-admin"), log);
        assertFalse(log.contains("??"), log);
        assertTrue(log.contains("Allowed week simulation"), log);
        assertTrue(log.contains("Signed in"), log);

        // Entzug wirkt sofort, auch in der laufenden Session
        String ownerCsrf = csrfOf(owner, "/admin/admins");
        mvc.perform(post("/admin/admins/" + user + "/remove").session(owner).param("_csrf", ownerCsrf))
                .andExpect(flash().attribute("success", "flash.subRemoved"));
        mvc.perform(get("/admin/accounts").session(sub)).andExpect(status().isForbidden());
        assertTrue(sub.isInvalid());
        mvc.perform(post("/admin/sso").header("Origin", FRONTEND)
                        .param("token", tokens.create(users.findById(user).orElseThrow())))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/admins/" + user + "/remove").session(owner).param("_csrf", ownerCsrf))
                .andExpect(flash().attribute("error", "error.notSub"));
    }

    @Test void accountReportsAdminAccessForSubAdmins() throws Exception {
        call(get("/account"), token, null).andExpect(jsonPath("$.adminAccess").value(false));
        jdbc.update("INSERT INTO admin_berechtigung (nutzer_id, erteilt_am) VALUES (?, now())", user);
        call(get("/account"), token, null).andExpect(jsonPath("$.adminAccess").value(true));
    }

    @Test void deletingAUserIsLoggedWithoutKeepingTheirEmail() throws Exception {
        var s = session(adminToken());
        String csrf = csrfOf(s, "/admin/accounts/" + user + "/delete");
        mvc.perform(post("/admin/accounts/" + user + "/delete").session(s).param("_csrf", csrf))
                .andExpect(redirectedUrl("/admin/accounts"));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM admin_protokoll WHERE aktion = 'USER_DELETED' AND ziel_id = ?",
                Integer.class, user));
        String log = mvc.perform(get("/admin/log").session(s)).andReturn().getResponse().getContentAsString();
        assertTrue(log.contains("(#" + user + ")"));
    }

    @Test void subAdminGetsShortLivedOneTimeTokenWithoutUsingUpTheAppToken() throws Exception {
        call(post("/account/admin-token"), token, null).andExpect(status().isBadRequest());   // kein Sub-Admin
        jdbc.update("INSERT INTO admin_berechtigung (nutzer_id, erteilt_am) VALUES (?, now())", user);
        String handoff = result(call(post("/account/admin-token"), token, null)).get("token").asText();
        assertNotEquals(token, handoff);
        mvc.perform(post("/admin/sso").header("Origin", FRONTEND).param("token", handoff))
                .andExpect(redirectedUrl("/admin/overview"));
        // Das Einmal-Token ist verbraucht, das normale App-Token gilt weiter
        mvc.perform(post("/admin/sso").header("Origin", FRONTEND).param("token", handoff))
                .andExpect(status().is3xxRedirection());
        call(get("/account"), token, null).andExpect(status().isOk());
        // Haupt-Admin hat dafür sein eigenes Login
        call(post("/account/admin-token"), adminToken(), null).andExpect(status().isBadRequest());
    }

    @Test void detailPageShowsFiguresWithoutHealthData() throws Exception {
        var s = session(adminToken());
        String html = mvc.perform(get("/admin/accounts/" + user).session(s).header("Accept-Language", "de"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Letztes Training"), html);
        assertTrue(html.contains("Konto sperren"));
        assertFalse(html.contains("Gewicht"));
        mvc.perform(get("/admin/accounts/9223372036854775807").session(s))
                .andExpect(redirectedUrl("/admin/accounts"));
    }

    @Test void suspendBlocksLoginAndTokensAndRemovesTelegramLinkAndIsLogged() throws Exception {
        var s = session(adminToken());
        String email = users.findById(user).orElseThrow().getEmail();
        jdbc.update("INSERT INTO telegram_verknuepfung (nutzer_id, chat_id, verbunden_am) VALUES (?, ?, now())",
                user, 987654321L);
        String csrf = csrfOf(s, "/admin/accounts/" + user);

        mvc.perform(post("/admin/accounts/" + user + "/suspend").session(s).param("enabled", "true"))
                .andExpect(status().isForbidden());                                   // ohne CSRF
        mvc.perform(post("/admin/accounts/" + user + "/suspend").session(s).param("_csrf", csrf)
                        .param("enabled", "true"))
                .andExpect(redirectedUrl("/admin/accounts/" + user))
                .andExpect(flash().attribute("success", "flash.suspended"));

        call(get("/account"), token, null).andExpect(jsonPath("$.message").value("Token is wrong."));
        login(email, PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("This account is suspended. Please contact support."));
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM telegram_verknuepfung WHERE nutzer_id = ?", Integer.class, user));
        // Falsches Passwort verrät den Sperrstatus nicht
        login(email, "Wrong-Password-1!")
                .andExpect(jsonPath("$.message").value("Email or password is wrong."));

        mvc.perform(post("/admin/accounts/" + user + "/suspend").session(s).param("_csrf", csrf)
                        .param("enabled", "false"))
                .andExpect(flash().attribute("success", "flash.unsuspended"));
        login(email, PASSWORD).andExpect(status().isOk());

        String log = mvc.perform(get("/admin/log").session(s)).andReturn().getResponse().getContentAsString();
        assertTrue(log.contains("Suspended account") && log.contains("Unsuspended account"), log);
        assertFalse(log.contains("??"), log);
    }

    @Test void logoutEverywhereInvalidatesOldTokens() throws Exception {
        var s = session(adminToken());
        call(get("/account"), token, null).andExpect(status().isOk());
        String csrf = csrfOf(s, "/admin/accounts/" + user);
        mvc.perform(post("/admin/accounts/" + user + "/logout-all").session(s).param("_csrf", csrf))
                .andExpect(flash().attribute("success", "flash.loggedOutAll"));
        call(get("/account"), token, null).andExpect(jsonPath("$.message").value("Token is wrong."));
        assertTrue(mvc.perform(get("/admin/log").session(s)).andReturn().getResponse().getContentAsString()
                .contains("Signed account out everywhere"));
    }

    @Test void adminsAndSubAdminsCannotBeSuspendedByLowerRoles() throws Exception {
        var owner = session(adminToken());
        Long adminId = cleanup.get(cleanup.size() - 1);
        String csrf = csrfOf(owner, "/admin/admins");
        mvc.perform(post("/admin/accounts/" + adminId + "/suspend").session(owner).param("_csrf", csrf)
                        .param("enabled", "true"))
                .andExpect(flash().attribute("error", "error.adminSuspend"));
        mvc.perform(post("/admin/accounts/" + adminId + "/logout-all").session(owner).param("_csrf", csrf))
                .andExpect(flash().attribute("error", "error.adminLogout"));
        assertFalse(users.findById(adminId).orElseThrow().isSuspended());

        // Sub-Admin (= user) darf sich selbst und andere Sub-Admins nicht sperren oder abmelden
        mvc.perform(post("/admin/admins").session(owner).param("_csrf", csrf)
                .param("email", users.findById(user).orElseThrow().getEmail()));
        var sub = session(token);
        String subCsrf = csrfOf(sub, "/admin/accounts");
        mvc.perform(post("/admin/accounts/" + user + "/suspend").session(sub).param("_csrf", subCsrf)
                        .param("enabled", "true"))
                .andExpect(flash().attribute("error", "error.ownerOnly"));
        mvc.perform(post("/admin/accounts/" + user + "/logout-all").session(sub).param("_csrf", subCsrf))
                .andExpect(flash().attribute("error", "error.ownerOnly"));
        assertFalse(users.findById(user).orElseThrow().isSuspended());
    }

    @Test void userListSortsAndIgnoresUnknownSortKeys() throws Exception {
        var s = session(adminToken());
        String html = mvc.perform(get("/admin/accounts?sort=name&dir=asc").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("aria-sort=\"ascending\""), html);
        mvc.perform(get("/admin/accounts?sort=password&dir=sideways").session(s)).andExpect(status().isOk());
    }

    @Test void supportMessagesCanBeSentLimitedListedAndClosed() throws Exception {
        call(post("/account/support"), token, Map.of("type", "OTHER", "message", "hello there"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Please choose a type."));
        call(post("/account/support"), token, Map.of("type", "WISH", "message", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Please write 5 to 2000 characters."));
        mvc.perform(post("/account/support").contentType("application/json")
                .content("{\"type\":\"WISH\",\"message\":\"hello there\"}")).andExpect(status().isBadRequest());
        call(post("/account/support"), token, Map.of("type", "PROBLEM", "message", "Plan <b>broken</b>"))
                .andExpect(status().isCreated());
        for (int i = 0; i < 4; i++)
            call(post("/account/support"), token, Map.of("type", "WISH", "message", "Idea number " + i))
                    .andExpect(status().isCreated());
        call(post("/account/support"), token, Map.of("type", "WISH", "message", "one too many"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("You have sent too many messages today. Please try again tomorrow."));

        // eigener Datenexport enthält die Nachrichten
        call(get("/account/export"), token, null).andExpect(jsonPath("$.supportMessages.length()").value(5));

        mvc.perform(get("/admin/support")).andExpect(status().is3xxRedirection());
        var s = session(adminToken());
        String html = mvc.perform(get("/admin/support").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("Plan &lt;b&gt;broken&lt;/b&gt;"), html);
        assertFalse(html.contains("<b>broken"), html);
        String csrf = csrfOf(s, "/admin/support");
        Long id = jdbc.queryForObject("SELECT MIN(id) FROM support_meldung WHERE nutzer_id = ?", Long.class, user);
        mvc.perform(post("/admin/support/" + id + "/done").session(s).param("done", "true"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/support/" + id + "/done").session(s).param("_csrf", csrf).param("done", "true"))
                .andExpect(redirectedUrl("/admin/support?state=open"))
                .andExpect(flash().attribute("success", "flash.supportDone"));
        assertNotNull(jdbc.queryForObject("SELECT erledigt_am FROM support_meldung WHERE id = ?",
                java.sql.Timestamp.class, id));
        String done = mvc.perform(get("/admin/support?state=done").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(done.contains("Plan &lt;b&gt;broken"), done);
        mvc.perform(post("/admin/support/999999/done").session(s).param("_csrf", csrf).param("done", "true"))
                .andExpect(flash().attribute("error", "error.supportNotFound"));
        assertTrue(mvc.perform(get("/admin/log").session(s)).andReturn().getResponse().getContentAsString()
                .contains("Marked message as done"));

        // Konto löschen entfernt die Nachrichten
        call(delete("/admin/users/" + user), adminToken(), null).andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM support_meldung WHERE nutzer_id = ?",
                Integer.class, user));
    }
}
