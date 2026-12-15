package de.bebetter.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Konto, Einstellungen, Avatar, Export, Löschen und „Training in numbers“ der Profilseite. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProfilePageIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    static final String PASSWORD = "Secure123!";

    String email;

    String newToken() throws Exception {
        email = UUID.randomUUID() + "@example.org";
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Tester", "email", email, "password", PASSWORD, "acceptTerms", true, "healthConsent", true))))
                .andExpect(status().isOk());
        return login(email, PASSWORD);
    }

    String login(String mail, String password) throws Exception {
        String body = mvc.perform(post("/auth").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", mail, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder r, Object body) throws Exception {
        r.header("Authorization", "Bearer " + token);
        if (body != null) r.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return r;
    }

    @Test
    void accountShowsDefaultsAndSavesLanguageAndAvatar() throws Exception {
        String token = newToken();
        mvc.perform(as(token, get("/account"), null))
                .andExpect(jsonPath("$.name").value("Tester"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.units").doesNotExist())
                .andExpect(jsonPath("$.avatarPreset").doesNotExist());

        // kg/lb gibt es nicht mehr: ohne andere Einstellung ist die Anfrage leer
        mvc.perform(as(token, put("/account/settings"), Map.of("units", "lb"))).andExpect(status().isBadRequest());

        // Sprache: zuerst nicht gewählt, dann eine der vier Sprachen; sie bleibt beim Avatar erhalten
        mvc.perform(as(token, get("/account"), null)).andExpect(jsonPath("$.language").doesNotExist());
        mvc.perform(as(token, put("/account/settings"), Map.of("language", "fr"))).andExpect(status().isBadRequest());
        mvc.perform(as(token, put("/account/settings"), Map.of("language", "uk")))
                .andExpect(jsonPath("$.language").value("uk"));

        mvc.perform(as(token, put("/account/avatar"), Map.of("preset", "unknown"))).andExpect(status().isBadRequest());
        mvc.perform(as(token, put("/account/avatar"), Map.of("preset", "bolt")))
                .andExpect(jsonPath("$.avatarPreset").value("bolt"))
                .andExpect(jsonPath("$.language").value("uk"));

        // eigenes Bild ersetzt die Vorlage; nur echte JPEG/PNG-Daten
        String fake = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString("hello".getBytes());
        mvc.perform(as(token, put("/account/avatar"), Map.of("image", fake))).andExpect(status().isBadRequest());
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F'};
        String image = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg);
        mvc.perform(as(token, put("/account/avatar"), Map.of("image", image)))
                .andExpect(jsonPath("$.avatarImage").value(image))
                .andExpect(jsonPath("$.avatarPreset").doesNotExist());
        byte[] tooBig = new byte[200 * 1024];
        tooBig[0] = (byte) 0xFF; tooBig[1] = (byte) 0xD8;
        mvc.perform(as(token, put("/account/avatar"),
                Map.of("image", "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(tooBig))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void newEmailNeedsPasswordAndNewPasswordWorksForLogin() throws Exception {
        String token = newToken();
        String other = UUID.randomUUID() + "@example.org";
        mvc.perform(as(token, put("/account"), Map.of("name", "New Name", "email", email)))
                .andExpect(jsonPath("$.name").value("New Name"));
        mvc.perform(as(token, put("/account"), Map.of("name", "New Name", "email", other)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").exists());
        mvc.perform(as(token, put("/account"), Map.of("name", "New Name", "email", other, "currentPassword", PASSWORD)))
                .andExpect(jsonPath("$.email").value(other));

        mvc.perform(as(token, put("/account/password"), Map.of("currentPassword", "Wrong123!", "newPassword", "Better456?")))
                .andExpect(jsonPath("$.errors.currentPassword").exists());
        mvc.perform(as(token, put("/account/password"), Map.of("currentPassword", PASSWORD, "newPassword", "short")))
                .andExpect(jsonPath("$.errors.newPassword").exists());
        mvc.perform(as(token, put("/account/password"), Map.of("currentPassword", PASSWORD, "newPassword", "Better456?")))
                .andExpect(status().isOk());
        login(other, "Better456?");
    }

    @Test
    void exportAndDeleteNeedTheOwnAccount() throws Exception {
        String token = newToken();
        mvc.perform(as(token, post("/profile"), json.readTree("""
                {"personal":{"age":23,"gender":"male","height":180,"weight":78.5},
                 "training":{"goal":"health","fitnessLevel":"beginner","trainingDays":["MON","WED","FRI"]}}""")))
                .andExpect(status().isOk());
        mvc.perform(as(token, get("/account/export"), null))
                .andExpect(jsonPath("$.account.email").value(email))
                .andExpect(jsonPath("$.profile", hasSize(1)))
                .andExpect(jsonPath("$.results", hasSize(0)))
                .andExpect(jsonPath("$.consents", hasSize(2)));

        mvc.perform(as(token, post("/account/password-check"), Map.of("password", "Wrong123!")))
                .andExpect(status().isBadRequest());
        mvc.perform(as(token, post("/account/password-check"), Map.of("password", PASSWORD)))
                .andExpect(status().isOk());
        mvc.perform(as(token, delete("/account"), Map.of("password", "Wrong123!")))
                .andExpect(status().isBadRequest());
        mvc.perform(as(token, delete("/account"), Map.of("password", PASSWORD))).andExpect(status().isOk());
        Integer left = jdbc.queryForObject("select count(*) from nutzer where email = ?", Integer.class, email);
        org.junit.jupiter.api.Assertions.assertEquals(0, left);
        // Token ist danach gesperrt
        mvc.perform(as(token, get("/account"), null)).andExpect(status().is4xxClientError());
    }

    @Test
    void summaryCountsSinceJoiningWithoutData() throws Exception {
        String token = newToken();
        mvc.perform(as(token, get("/records/summary"), null))
                .andExpect(jsonPath("$.trainings").value(0))
                .andExpect(jsonPath("$.longestStreak").value(0))
                .andExpect(jsonPath("$.weeksWithBeBetter").value(1))
                .andExpect(jsonPath("$.volumeKg").value(0))
                .andExpect(jsonPath("$.favorites", hasSize(0)));
    }

    static final String PROFILE = """
            {"personal":{"age":23,"gender":"male","height":180,"weight":78.5},
             "training":{"goal":"fat_loss","fitnessLevel":"beginner","trainingDays":["MON","WED","FRI"]}}""";

    static String jpeg(int size) {
        byte[] b = new byte[size];
        b[0] = (byte) 0xFF; b[1] = (byte) 0xD8; b[2] = (byte) 0xFF;
        return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(b);
    }

    @Test
    void weightOfTodayReplacesTheEntryAndUpdatesTheProfile() throws Exception {
        String token = newToken();
        mvc.perform(as(token, post("/profile"), json.readTree(PROFILE))).andExpect(status().isOk());
        mvc.perform(as(token, get("/body/weights"), null))
                .andExpect(jsonPath("$.entries", hasSize(0)))
                .andExpect(jsonPath("$.goal").value("fat_loss"));
        mvc.perform(as(token, put("/body/weights/today"), Map.of("weight", 20))).andExpect(status().isBadRequest());
        mvc.perform(as(token, put("/body/weights/today"), Map.of("weight", 77.94)))
                .andExpect(jsonPath("$.entries", hasSize(1)))
                .andExpect(jsonPath("$.entries[0].weight").value(77.9));
        mvc.perform(as(token, put("/body/weights/today"), Map.of("weight", 77.6)))
                .andExpect(jsonPath("$.entries", hasSize(1)))
                .andExpect(jsonPath("$.entries[0].weight").value(77.6));
        mvc.perform(as(token, get("/profile"), null))
                .andExpect(jsonPath("$.personal.weight").value(77.6))
                .andExpect(jsonPath("$.nextPlanFrom").doesNotExist());   // Wiegen plant nicht neu

        mvc.perform(as(token, put("/body/goal-weight"), Map.of("goalWeight", 75)))
                .andExpect(jsonPath("$.goalWeight").value(75.0));
        mvc.perform(as(token, put("/body/goal-weight"), Map.of()))
                .andExpect(jsonPath("$.goalWeight").doesNotExist());

        String date = json.readTree(mvc.perform(as(token, get("/body/weights"), null)).andReturn()
                .getResponse().getContentAsString()).get("today").asText();
        mvc.perform(as(token, delete("/body/weights/" + date), null)).andExpect(jsonPath("$.entries", hasSize(0)));
    }

    @Test
    void onePhotoPerDayOnlyForTheOwner() throws Exception {
        String token = newToken();
        String other = newToken();
        mvc.perform(as(token, put("/body/photos/today"), Map.of("image", "data:image/png;base64,AAAA",
                "thumbnail", jpeg(100)))).andExpect(status().isBadRequest());
        mvc.perform(as(token, put("/body/photos/today"), Map.of("image", jpeg(500 * 1024),
                "thumbnail", jpeg(100)))).andExpect(status().isBadRequest());
        mvc.perform(as(token, put("/body/photos/today"), Map.of("image", jpeg(2000), "thumbnail", jpeg(100))))
                .andExpect(jsonPath("$.photos", hasSize(1)));
        String body = mvc.perform(as(token, put("/body/photos/today"),
                        Map.of("image", jpeg(3000), "thumbnail", jpeg(120))))
                .andExpect(jsonPath("$.photos", hasSize(1))).andReturn().getResponse().getContentAsString();
        String date = json.readTree(body).get("photos").get(0).get("date").asText();
        mvc.perform(as(token, get("/body/photos/" + date), null)).andExpect(jsonPath("$.image").value(jpeg(3000)));

        mvc.perform(as(other, get("/body/photos"), null)).andExpect(jsonPath("$.photos", hasSize(0)));
        mvc.perform(as(other, get("/body/photos/" + date), null)).andExpect(status().isBadRequest());
        mvc.perform(as(other, delete("/body/photos/" + date), null)).andExpect(status().isBadRequest());

        mvc.perform(as(token, get("/account/export"), null)).andExpect(jsonPath("$.progressPhotos", hasSize(1)));
        mvc.perform(as(token, delete("/body/photos/" + date), null)).andExpect(jsonPath("$.photos", hasSize(0)));
    }

    @Test
    void designCanOnlyBeAnExistingOne() throws Exception {
        String token = newToken();
        mvc.perform(as(token, get("/account"), null)).andExpect(jsonPath("$.design").value("liquid-glass"));
        mvc.perform(as(token, put("/account/settings"), Map.of("design", "pink"))).andExpect(status().isBadRequest());
        mvc.perform(as(token, put("/account/settings"), Map.of("design", "night-lime")))
                .andExpect(jsonPath("$.design").value("night-lime"));
        mvc.perform(as(token, put("/account/settings"), Map.of("design", "liquid-glass")))
                .andExpect(jsonPath("$.design").value("liquid-glass"));
        for (String light : new String[] {"white-neon", "white-glass"}) {
            mvc.perform(as(token, put("/account/settings"), Map.of("design", light)))
                    .andExpect(jsonPath("$.design").value(light));
        }
    }
}
