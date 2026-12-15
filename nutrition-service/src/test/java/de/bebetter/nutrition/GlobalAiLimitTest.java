package de.bebetter.nutrition;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.bebetter.nutrition.profile.ProfileClient;
import de.bebetter.nutrition.profile.TrainingProfile;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Gemeinsames Tageslimit aller Nutzer: viele Konten können das KI-Kontingent nicht leerräumen. */
@SpringBootTest(properties = "nutrition.ai-requests-per-day=2")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GlobalAiLimitTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    @MockitoBean ProfileClient profiles;

    private final MockMultipartFile jpeg = new MockMultipartFile("image", "meal.jpg", "image/jpeg",
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0});

    @BeforeEach
    void clean() {
        db.sql("TRUNCATE ki_einwilligung, ernaehrungsprofil, ernaehrungsplan, plan_mahlzeit, mahlzeit_eintrag, ki_nutzung, gericht_bild")
                .update();
        when(profiles.load(anyString())).thenReturn(
                new TrainingProfile(30, "male", 180, new BigDecimal("80.0"), "muscle_gain", 3));
    }

    private static MockHttpServletRequestBuilder as(long userId, MockHttpServletRequestBuilder request) {
        return request.with(jwt().jwt(j -> j.subject(String.valueOf(userId)).claim("role", "USER"))
                .authorities(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @Test
    void allUsersTogetherShareOneDailyLimit() throws Exception {
        for (long user = 1; user <= 3; user++) mvc.perform(as(user, post("/nutrition/consent")));
        mvc.perform(as(1, multipart("/nutrition/photo").file(jpeg))).andExpect(status().isOk());
        mvc.perform(as(2, multipart("/nutrition/photo").file(jpeg))).andExpect(status().isOk());
        // Dritter Nutzer hat sein eigenes Limit noch frei, das gemeinsame ist aber verbraucht
        mvc.perform(as(3, multipart("/nutrition/photo").file(jpeg)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(
                        "The AI has reached its limit for today. Please try again tomorrow. You can still add food manually."));
        // Abgelehnte Anfrage zählt nicht gegen das eigene Limit
        mvc.perform(as(3, get("/nutrition/status"))).andExpect(jsonPath("$.usage.photosLeft").value(20));
    }
}
