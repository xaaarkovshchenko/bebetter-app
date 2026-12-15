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

    @Test
    void loggedSetsUseTheirOwnRepsAndCount() {
        // 3 Sätze mit 10 + 8 + 6 Wdh.: (24 × 3 s + 3 × 90 s) = 342 s; 5,0 × 80 × 0,095 h = 38 kcal
        assertEquals(38, CalorieEstimate.kcalTotal("quads", 3, 24, new BigDecimal("80")));
        // gleiche Sätze wie geplant ergeben dieselbe Schätzung wie bisher
        assertEquals(CalorieEstimate.kcal("quads", 3, 10, new BigDecimal("80")),
                CalorieEstimate.kcalTotal("quads", 3, 30, new BigDecimal("80")));
        // ohne einzelne Sätze: Plan × bester Satz
        assertEquals(40, CalorieEstimate.kcalFor("quads", 3, 10, 0, 0, new BigDecimal("80")));
        assertEquals(38, CalorieEstimate.kcalFor("quads", 3, 10, 3, 24, new BigDecimal("80")));
        assertNull(CalorieEstimate.kcalTotal("quads", 3, 24, null));
    }
}
