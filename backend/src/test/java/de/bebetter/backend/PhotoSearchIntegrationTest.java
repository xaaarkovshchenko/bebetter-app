package de.bebetter.backend;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** Bildersuche ohne PEXELS_API_KEY: klare 503-Meldung statt Absturz; Admin hat keinen Zugriff. */
class PhotoSearchIntegrationTest extends Sprint5Support {

    @Test void withoutKeyAnswers503WithHint() throws Exception {
        call(get("/photos/search").param("query", "salad"), token, null)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", containsString("PEXELS_API_KEY")));
    }

    @Test void emptyQueryIsRejected() throws Exception {
        call(get("/photos/search").param("query", " "), token, null)
                .andExpect(status().isBadRequest());
    }

    @Test void onlyUsersMaySearch() throws Exception {
        call(get("/photos/search").param("query", "salad"), adminToken(), null)
                .andExpect(status().isBadRequest())   // Projektkonvention: fehlende Rechte = 400
                .andExpect(jsonPath("$.message").exists());
    }
}
