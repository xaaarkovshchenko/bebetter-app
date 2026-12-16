package de.bebetter.backend;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Grenzen gegen Passwort-Raten und Massenregistrierung (HTTP 429). */
@SpringBootTest(properties = {
        "limits.login-failures-per-email=3",
        "limits.login-per-ip-per-minute=8",
        "limits.registrations-per-ip-per-hour=2",
        "limits.password-failures-per-user=2"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AttemptLimitIntegrationTest {

    static final String PASSWORD = "Secure123!";

    @Autowired MockMvc mvc;

    String email() { return UUID.randomUUID() + "@example.org"; }

    ResultActions register(String email, String ip) throws Exception {
        return mvc.perform(post("/users").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Max\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"acceptTerms\":true,\"healthConsent\":true}"));
    }

    ResultActions login(String email, String password, String ip) throws Exception {
        return mvc.perform(post("/auth").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    String token(String email, String ip) throws Exception {
        String body = login(email, PASSWORD, ip).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void wrongPasswordsLockTheEmailEvenWithTheRightPassword() throws Exception {
        String email = email();
        register(email, "10.0.0.1").andExpect(status().isOk());
        for (int i = 0; i < 3; i++)
            login(email, "Wrong123!", "10.0.1." + i).andExpect(status().isBadRequest());
        // Gesperrt, auch mit richtigem Passwort und von einer anderen Adresse
        login(email, PASSWORD, "10.0.2.1")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message").value("Too many attempts. Please try again in a few minutes."));
    }

    @Test
    void successfulLoginResetsFailures() throws Exception {
        String email = email();
        register(email, "10.0.3.1").andExpect(status().isOk());
        login(email, "Wrong123!", "10.0.3.2").andExpect(status().isBadRequest());
        login(email, "Wrong123!", "10.0.3.2").andExpect(status().isBadRequest());
        login(email, PASSWORD, "10.0.3.2").andExpect(status().isOk());
        login(email, "Wrong123!", "10.0.3.2").andExpect(status().isBadRequest());
        login(email, PASSWORD, "10.0.3.2").andExpect(status().isOk());
    }

    @Test
    void oneAddressCannotTryManyAccounts() throws Exception {
        for (int i = 0; i < 8; i++)
            login(email(), "Wrong123!", "10.0.4.1").andExpect(status().isBadRequest());
        login(email(), "Wrong123!", "10.0.4.1").andExpect(status().isTooManyRequests());
        login(email(), "Wrong123!", "10.0.4.2").andExpect(status().isBadRequest());
    }

    @Test
    void registrationsPerAddressAreLimited() throws Exception {
        register(email(), "10.0.5.1").andExpect(status().isOk());
        register(email(), "10.0.5.1").andExpect(status().isOk());
        register(email(), "10.0.5.1").andExpect(status().isTooManyRequests());
        register(email(), "10.0.5.2").andExpect(status().isOk());
    }

    @Test
    void wrongCurrentPasswordIsLimitedPerUser() throws Exception {
        String email = email();
        register(email, "10.0.6.1").andExpect(status().isOk());
        String token = token(email, "10.0.6.1");
        for (int i = 0; i < 2; i++)
            mvc.perform(put("/account/password").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"Wrong123!\",\"newPassword\":\"Newpass123!\"}"))
                    .andExpect(status().isBadRequest());
        mvc.perform(post("/account/password-check").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isTooManyRequests());
    }
}
