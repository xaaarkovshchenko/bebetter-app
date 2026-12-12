package de.bebetter.backend.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CalorieEstimateTest {

    @Test
    void largeMuscleGroupsUseHigherMet() {
        assertEquals(5.0, CalorieEstimate.met("quads"));
        assertEquals(5.0, CalorieEstimate.met("back"));
        assertEquals(3.5, CalorieEstimate.met("biceps"));
        assertEquals(3.5, CalorieEstimate.met(null));
    }

    @Test
    void minutesFromSetsRepsAndRest() {
        // 3 Sätze × (10 × 3 s + 90 s) = 360 s = 6 min
        assertEquals(6.0, CalorieEstimate.minutes(3, 10), 1e-9);
    }

    @Test
    void kcalIsMetTimesWeightTimesHours() {
        // 5,0 × 80 kg × 0,1 h = 40 kcal
        assertEquals(40, CalorieEstimate.kcal("quads", 3, 10, new BigDecimal("80")));
        // 3,5 × 80 × 0,1 = 28
        assertEquals(28, CalorieEstimate.kcal("chest", 3, 10, new BigDecimal("80")));
    }

    @Test
    void noEstimateWithoutBodyWeightOrSets() {
        assertNull(CalorieEstimate.kcal("quads", 3, 10, null));
        assertNull(CalorieEstimate.kcal("quads", 0, 10, new BigDecimal("80")));
    }
}
