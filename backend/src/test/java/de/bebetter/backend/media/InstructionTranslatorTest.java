package de.bebetter.backend.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class InstructionTranslatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static String reply(String arrayJson) throws Exception {
        return JSON.writeValueAsString(java.util.Map.of("candidates", List.of(java.util.Map.of("content",
                java.util.Map.of("parts", List.of(java.util.Map.of("text", arrayJson)))))));
    }

    @Test
    void takesTheTranslatedStepsWhenTheCountMatches() throws Exception {
        var steps = InstructionTranslator.parse(JSON.readTree(reply("[\"Schritt eins\",\"Schritt zwei\"]")), 2);
        assertEquals(List.of("Schritt eins", "Schritt zwei"), steps);
    }

    @Test
    void rejectsAnswersWithAnotherNumberOfSteps() throws Exception {
        assertNull(InstructionTranslator.parse(JSON.readTree(reply("[\"nur einer\"]")), 2));
    }

    @Test
    void rejectsEmptyStepsAndNonJson() throws Exception {
        assertNull(InstructionTranslator.parse(JSON.readTree(reply("[\"a\",\"\"]")), 2));
        assertNull(InstructionTranslator.parse(JSON.readTree(reply("kein json")), 1));
        assertNull(InstructionTranslator.parse(null, 1));
    }

    @Test
    void picksTheFirstSupportedLanguageOfTheHeader() {
        assertEquals("de", RequestLanguage.pick("de-DE,de;q=0.9,en;q=0.8"));
        assertEquals("uk", RequestLanguage.pick("fr-FR, uk-UA;q=0.8"));
        assertEquals("en", RequestLanguage.pick("fr-FR"));
        assertEquals("en", RequestLanguage.pick(null));
    }
}
