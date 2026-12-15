package de.bebetter.backend.rules;

import de.bebetter.backend.catalog.LoadType;
import de.bebetter.backend.rules.LevelCheck.Entry;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Regel „Wechsel auf Fortgeschritten“ ohne Datenbank. */
class LevelCheckTest {

    static final LocalDate START = LocalDate.of(2026, 1, 5);

    static Entry weighted(String chain, LocalDate date, String kg, int reps) {
        return new Entry(chain, 0, LoadType.TOTAL, date, new BigDecimal(kg), reps);
    }

    /**
     * 13 Wochen, 3 Trainings pro Woche (39 Trainingstage), 4 Übungen. Bis zur Woche 8 steigen alle
     * Übungen wöchentlich; danach nur noch die ersten {@code progressing} Übungen.
     */
    static List<Entry> history(int progressing) {
        List<Entry> list = new ArrayList<>();
        for (int week = 0; week < 13; week++) {
            for (int day = 0; day < 3; day++) {
                LocalDate date = START.plusWeeks(week).plusDays(day * 2);
                for (int ex = 0; ex < 4; ex++) {
                    boolean grows = week < 8 || ex < progressing;
                    int kg = 20 + (grows ? week : 7);
                    list.add(weighted("ex" + ex, date, String.valueOf(kg), 10));
                }
            }
        }
        list.sort(Comparator.comparing(Entry::date));
        return list;
    }

    static final LocalDate TODAY = START.plusWeeks(13);

    @Test void stalledBeginnerGetsSuggestion() {
        var out = LevelCheck.check(history(1), TODAY);
        assertEquals(13, out.weeks());
        assertEquals(39, out.trainings());
        assertEquals(4, out.checked());
        assertEquals(1, out.progressed());
        assertTrue(out.suggest());
    }

    @Test void halfOfExercisesProgressingIsStillBeginnerProgress() {
        var out = LevelCheck.check(history(2), TODAY);
        assertEquals(2, out.progressed());
        assertFalse(out.suggest());   // genau 50 % ist nicht „weniger als die Hälfte“
    }

    @Test void tooEarlyEvenIfStalled() {
        var out = LevelCheck.check(history(0), START.plusWeeks(11).plusDays(6));
        assertEquals(11, out.weeks());
        assertFalse(out.suggest());
    }

    @Test void tooFewTrainingsEvenIfLongAndStalled() {
        // nur jede zweite Woche ein Training: 13 Trainingstage in 26 Wochen
        List<Entry> list = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            list.add(weighted("ex0", START.plusWeeks(i * 2L), "30", 10));
        }
        var out = LevelCheck.check(list, START.plusWeeks(26));
        assertEquals(13, out.trainings());
        assertFalse(out.suggest());
    }

    @Test void noTrainingInLastFourWeeksMeansNoSuggestion() {
        var out = LevelCheck.check(history(0), TODAY.plusWeeks(8));
        assertEquals(0, out.checked());
        assertFalse(out.suggest());
    }

    @Test void emptyHistory() {
        var out = LevelCheck.check(List.of(), TODAY);
        assertFalse(out.suggest());
        assertEquals(0, out.trainings());
    }

    @Test void harderVariantCountsAsProgress() {
        var before = new Entry("push", 0, LoadType.BODYWEIGHT, TODAY.minusWeeks(6), null, 20);
        var after = new Entry("push", 1, LoadType.BODYWEIGHT, TODAY.minusWeeks(1), null, 8);
        assertTrue(LevelCheck.higher(after, before));
        var out = LevelCheck.check(List.of(before, after), TODAY);
        assertEquals(1, out.checked());
        assertEquals(1, out.progressed());
    }

    @Test void moreRepsAtSameWeightCountsAsProgress() {
        var a = weighted("x", TODAY.minusWeeks(6), "40", 8);
        var b = weighted("x", TODAY.minusWeeks(2), "40", 9);
        assertTrue(LevelCheck.higher(b, a));
        assertFalse(LevelCheck.higher(a, b));
    }

    @Test void exerciseNewInWindowComparesWithItsFirstResult() {
        var a = weighted("new", TODAY.minusWeeks(3), "40", 8);
        var b = weighted("new", TODAY.minusWeeks(1), "40", 8);
        var out = LevelCheck.check(List.of(a, b), TODAY);
        assertEquals(1, out.checked());
        assertEquals(0, out.progressed());
        // nur ein Ergebnis: nicht vergleichbar
        assertEquals(0, LevelCheck.check(List.of(a), TODAY).checked());
    }
}
