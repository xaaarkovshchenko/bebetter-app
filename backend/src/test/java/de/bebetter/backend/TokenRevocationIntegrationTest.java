package de.bebetter.backend;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Abmelden und Passwortwechsel machen Tokens dauerhaft und auf allen Geräten ungültig. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TokenRevocationIntegrationTest {

    static final String PASSWORD = "Secure123!";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    String register() throws Exception {
        String email = UUID.randomUUID() + "@example.org";
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Max\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"acceptTerms\":true,\"healthConsent\":true}"))
                .andExpect(status().isOk());
        return email;
    }

    String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/auth").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    org.springframework.test.web.servlet.ResultActions check(String token) throws Exception {
        return mvc.perform(get("/auth/check").header("Authorization", "Bearer " + token));
    }

    @Test
    void logoutIsStoredInTheDatabase() throws Exception {
        String token = login(register(), PASSWORD);
        check(token).andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Token is valid."));
        mvc.perform(delete("/auth").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        check(token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Token is wrong."));
        // Liegt in der Tabelle, gilt also auch nach einem Neustart
        String id = new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]))
                .replaceAll(".*\"jti\":\"([^\"]+)\".*", "$1");
        assertEquals(1, jdbc.queryForObject("select count(*) from token_sperre where token_id = ?", Integer.class, id));
    }

    @Test
    void passwordChangeLogsOutAllOtherDevices() throws Exception {
        String email = register();
        String phone = login(email, PASSWORD);
        String laptop = login(email, PASSWORD);

        String body = mvc.perform(put("/account/password").header("Authorization", "Bearer " + laptop)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"Newpass123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password changed."))
                .andExpect(jsonPath("$.token").isString())
                .andReturn().getResponse().getContentAsString();
        String fresh = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");

        check(phone).andExpect(status().isBadRequest());
        check(laptop).andExpect(status().isBadRequest());
        check(fresh).andExpect(status().isOk());
        mvc.perform(get("/account").header("Authorization", "Bearer " + fresh)).andExpect(status().isOk());
        check(login(email, "Newpass123!")).andExpect(status().isOk());
    }
}
