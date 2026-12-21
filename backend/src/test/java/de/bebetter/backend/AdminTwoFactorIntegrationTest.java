package de.bebetter.backend;

import de.bebetter.backend.security.TotpService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Zwei-Faktor-Anmeldung im Adminbereich (hier eingeschaltet; die übrigen Tests laufen ohne). */
@TestPropertySource(properties = "admin.two-factor.enabled=true")
class AdminTwoFactorIntegrationTest extends Sprint5Support {

    static final String FRONTEND = "http://localhost:5173";
    @Autowired TotpService totp;

    MockHttpSession sso(String bearer) throws Exception {
        return (MockHttpSession) mvc.perform(post("/admin/sso").header("Origin", FRONTEND).param("token", bearer))
                .andExpect(redirectedUrl("/admin/2fa")).andReturn().getRequest().getSession(false);
    }

    /** Erste Anmeldung: Einrichtung. Gibt die fertige Session zurück; Geheimnis und Codes landen in den Feldern. */
    String secret;
    List<String> recovery;
    de.bebetter.backend.domain.User admin;

    /** Ein Token für denselben Admin (jeder Aufruf ein neues Übergabe-Token). */
    String again() {
        if (admin == null) {
            String first = adminToken();
            admin = users.findById(cleanup.get(cleanup.size() - 1)).orElseThrow();
            return first;
        }
        return tokens.create(admin);
    }

    @SuppressWarnings("unchecked")
    MockHttpSession enrol(String bearer) throws Exception {
        var pending = sso(bearer);
        String html = mvc.perform(get("/admin/2fa").session(pending)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("class=\"qr\"") && !html.contains("otpauth"), "QR als SVG, ohne Rohlink im HTML");
        secret = (String) pending.getAttribute("twofaSecret");
        assertNotNull(secret);
        var result = mvc.perform(post("/admin/2fa").session(pending).with(csrf())
                        .param("code", totp.code(secret, totp.currentStep())))
                .andExpect(redirectedUrl("/admin/2fa/codes")).andReturn();
        recovery = (List<String>) result.getFlashMap().get("recoveryCodes");
        assertEquals(8, recovery.size());
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test void firstLoginSetsUpTheSecondFactorAndOnlyThenGivesAdminAccess() throws Exception {
        String bearer = again();
        var pending = sso(bearer);
        // bis zum Code: keine Admin-Rechte
        mvc.perform(get("/admin/overview").session(pending)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(FRONTEND + "/login"));
        // falscher Code
        mvc.perform(get("/admin/2fa").session(pending)).andExpect(status().isOk());
        mvc.perform(post("/admin/2fa").session(pending).with(csrf()).param("code", "000000"))
                .andExpect(redirectedUrl("/admin/2fa")).andExpect(flash().attribute("error", "error.twofaWrong"));
        mvc.perform(get("/admin/overview").session(pending)).andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/2fa").session(pending).param("code", "123456")).andExpect(status().isForbidden());

        var s = enrol(again());
        mvc.perform(get("/admin/overview").session(s)).andExpect(status().isOk());
        // das Geheimnis liegt nicht im Klartext in der Datenbank
        String stored = jdbc.queryForObject("select secret_enc from admin_2fa", String.class);
        assertFalse(stored.contains(secret));
        // Codes nur einmal sichtbar
        String page = mvc.perform(get("/admin/2fa/codes").session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(page.contains(recovery.get(0)), page);
        mvc.perform(get("/admin/2fa/codes").session(s)).andExpect(redirectedUrl("/admin/overview"));
    }

    @Test void laterLoginsNeedPasswordTokenPlusCodeAndEveryCodeWorksOnce() throws Exception {
        enrol(again());
        var pending = sso(again());
        String html = mvc.perform(get("/admin/2fa").session(pending)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(html.contains("class=\"qr\""), "keine neue Einrichtung");
        // derselbe Code (gleicher Schritt) ist verbraucht
        mvc.perform(post("/admin/2fa").session(pending).with(csrf()).param("code", totp.code(secret, totp.currentStep())))
                .andExpect(flash().attribute("error", "error.twofaWrong"));
        // der nächste Schritt gilt
        var ok = mvc.perform(post("/admin/2fa").session(pending).with(csrf())
                        .param("code", totp.code(secret, totp.currentStep() + 1)))
                .andExpect(redirectedUrl("/admin/overview")).andReturn();
        mvc.perform(get("/admin/overview").session((MockHttpSession) ok.getRequest().getSession(false)))
                .andExpect(status().isOk());

        // Wiederherstellungscode: einmal gültig, Schreibweise egal
        var third = sso(again());
        String code = recovery.get(0).toUpperCase().replace("-", " ");
        mvc.perform(post("/admin/2fa").session(third).with(csrf()).param("code", code))
                .andExpect(redirectedUrl("/admin/overview"));
        var fourth = sso(again());
        mvc.perform(post("/admin/2fa").session(fourth).with(csrf()).param("code", recovery.get(0)))
                .andExpect(flash().attribute("error", "error.twofaWrong"));
    }

    @Test void tooManyWrongCodesLockTheAccountTemporarily() throws Exception {
        enrol(again());
        var pending = sso(again());
        for (int i = 0; i < 5; i++)
            mvc.perform(post("/admin/2fa").session(pending).with(csrf()).param("code", "11111" + i))
                    .andExpect(flash().attribute("error", "error.twofaWrong"));
        mvc.perform(post("/admin/2fa").session(pending).with(csrf())
                        .param("code", totp.code(secret, totp.currentStep() + 1)))
                .andExpect(flash().attribute("error", "error.twofaLocked"));
    }

    @Test void ownerCanResetASubAdminAndSubAdminsAlsoNeedTheCode() throws Exception {
        var owner = enrol(again());
        String csrfToken = csrfOf(owner, "/admin/admins");
        String email = users.findById(user).orElseThrow().getEmail();
        mvc.perform(post("/admin/admins").session(owner).param("_csrf", csrfToken).param("email", email))
                .andExpect(flash().attribute("success", "flash.subAdded"));
        enrol(token);   // Sub-Admin aus dem App-Konto: nur noch Code (kein Passwort in dieser Adressleiste)
        assertEquals(1, jdbc.queryForObject("select count(*) from admin_2fa where nutzer_id = ?", Integer.class, user));
        mvc.perform(post("/admin/admins/" + user + "/2fa-reset").session(owner).param("_csrf", csrfToken))
                .andExpect(flash().attribute("success", "flash.twofaReset"));
        assertEquals(0, jdbc.queryForObject("select count(*) from admin_2fa where nutzer_id = ?", Integer.class, user));
        assertEquals(0, jdbc.queryForObject("select count(*) from admin_2fa_recovery where nutzer_id = ?", Integer.class, user));
        assertTrue(mvc.perform(get("/admin/log").session(owner)).andReturn().getResponse().getContentAsString()
                .contains("Reset two-factor sign-in"));
    }

    private String csrfOf(MockHttpSession s, String path) throws Exception {
        var html = mvc.perform(get(path).session(s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var m = java.util.regex.Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        assertTrue(m.find(), html);
        return m.group(1);
    }
}
