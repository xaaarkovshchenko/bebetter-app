package de.bebetter.backend.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class ExerciseMediaTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void picksClosestNameWithMatchingEquipment() throws Exception {
        var data = JSON.readTree("""
                [{"exerciseId":"a","name":"barbell incline bench press","gifUrl":"https://x/a.gif"},
                 {"exerciseId":"b","name":"dumbbell incline bench press","gifUrl":"https://x/b.gif"},
                 {"exerciseId":"c","name":"dumbbell incline fly","gifUrl":"https://x/c.gif"}]""");
        assertEquals("b", ExerciseMedia.best("dumbbell incline bench press", data).path("exerciseId").asText());
    }

    @Test
    void rejectsWeakOrWrongEquipmentMatches() throws Exception {
        var data = JSON.readTree("""
                [{"exerciseId":"a","name":"barbell curl","gifUrl":"https://x/a.gif"},
                 {"exerciseId":"b","name":"cable seated row with a very long different name","gifUrl":"https://x/b.gif"}]""");
        assertNull(ExerciseMedia.best("dumbbell biceps curl", data));
        assertNull(ExerciseMedia.best("anything", JSON.readTree("{}")));
    }

    @Test
    void hyphensAndPluralsDoNotMatter() {
        assertTrue(ExerciseMedia.score("push up", "push-up") == 1.0);
        assertTrue(ExerciseMedia.score("split squat", "split squats") == 1.0);
    }
}
