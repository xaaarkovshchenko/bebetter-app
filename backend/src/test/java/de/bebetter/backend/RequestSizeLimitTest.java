package de.bebetter.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Zu große Anfragen werden abgelehnt, bevor sie eingelesen werden. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RequestSizeLimitTest {

    @Autowired MockMvc mvc;

    @Test
    void rejectsBodiesOverOneMegabyte() throws Exception {
        byte[] body = new byte[1024 * 1024 + 1];
        java.util.Arrays.fill(body, (byte) 'a');
        mvc.perform(post("/auth").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.message").value("The request is too large."));
    }

    @Test
    void normalRequestsStillWork() throws Exception {
        mvc.perform(post("/auth").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.org\",\"password\":\"Wrong123!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email or password is wrong."));
    }
}
