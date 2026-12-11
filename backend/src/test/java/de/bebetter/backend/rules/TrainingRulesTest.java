package de.bebetter.backend.rules;

import de.bebetter.backend.catalog.CatalogEntry;
import de.bebetter.backend.catalog.Equipment;
import de.bebetter.backend.catalog.LoadType;
import de.bebetter.backend.catalog.WeightSteps;
import de.bebetter.backend.domain.FitnessLevel;
import de.bebetter.backend.domain.Gender;
import de.bebetter.backend.domain.Goal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

/** Reine Regeltests ohne Datenbank: Rechenbeispiele aus der Anforderung. */
class TrainingRulesTest {

    static final WeightSteps ONE_KG = new WeightSteps(
            java.util.stream.IntStream.rangeClosed(1, 60).mapToObj(BigDecimal::valueOf).toList());
    static final WeightSteps PLATES = WeightSteps.of("20", "22.5", "25", "27.5", "30");
    static final WeightSteps ASSIST = WeightSteps.of("5", "10", "15", "20", "25", "30", "35", "40");
    static final LocalDate DAY = LocalDate.of(2026, 12, 7);

    static CatalogEntry weighted(WeightSteps steps) {
        return new CatalogEntry("x", "X", "chest", Equipment.DUMBBELL, LoadType.PER_HAND, steps,
                new BigDecimal("0.12"), false, EnumSet.allOf(Goal.class), null, null);
    }

    static CatalogEntry bodyweight(String easier, String harder) {
        return new CatalogEntry("bw", "BW", "chest", Equipment.BODYWEIGHT, LoadType.BODYWEIGHT,
                WeightSteps.NONE, null, false, EnumSet.allOf(Goal.class), easier, harder);
    }

    static CatalogEntry assisted() {
        return new CatalogEntry("ap", "AP", "back", Equipment.MACHINE, LoadType.ASSISTED, ASSIST,
                new BigDecimal("0.6"), false, EnumSet.allOf(Goal.class), null, null);
    }

    static final StartWeight.Person MAN = new StartWeight.Person(25, Gender.MALE, 180,
            new BigDecimal("80"), FitnessLevel.BEGINNER, Goal.MUSCLE_GAIN);

    static Progression.Last last(String kg, int reps) {
        return new Progression.Last(kg == null ? null : new BigDecimal(kg), reps, DAY);
    }

    static Progression.Suggestion next(CatalogEntry e, Goal goal, Progression.Last last) {
        return Progression.next(e, goal, last, DAY.plusWeeks(1), MAN);
    }

    static void assertKg(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), expected + " != " + actual);
    }

    // ---- Sätze und feste Wiederholungszahl ----

    @Test void repSchemePerGoal() {
        assertEquals(new RepScheme(3, 10), RepScheme.of(Goal.MUSCLE_GAIN));
        assertEquals(new RepScheme(3, 15), RepScheme.of(Goal.FAT_LOSS));
        assertEquals(new RepScheme(2, 15), RepScheme.of(Goal.HEALTH));
        assertEquals(8, RepScheme.of(Goal.MUSCLE_GAIN).keep());
        assertEquals(12, RepScheme.of(Goal.MUSCLE_GAIN).jump());
        assertEquals(12, RepScheme.of(Goal.FAT_LOSS).keep());
        assertEquals(18, RepScheme.of(Goal.FAT_LOSS).jump());
    }

    // ---- Muskelaufbau 3 × 10: Gewicht aus erreichten Wiederholungen (1-kg-Schritte) ----

    @ParameterizedTest
    @CsvSource({
            "20,12,22",   // 12+: × 1,075 = 21,5 → aufgerundet 22
            "40,14,43",
            "10,12,11",
            "20,11,21",   // 10–11: eine Stufe hoch
            "20,10,21",
            "20,9,20",    // 8–9: gleich
            "20,8,20",
            "20,7,19",    // unter 8: eine Stufe leichter
            "1,5,1"})     // keine niedrigere Stufe
    void muscleGainWeightFromReps(String from, int reps, String to) {
        var s = next(weighted(ONE_KG), Goal.MUSCLE_GAIN, last(from, reps));
        assertKg(to, s.weight());
        assertEquals(10, s.repTarget());
    }

    @Test void muscleGainRoundsUpToNextAvailablePlateStep() {
        assertKg("22.5", next(weighted(PLATES), Goal.MUSCLE_GAIN, last("20", 12)).weight());
        assertKg("27.5", next(weighted(PLATES), Goal.MUSCLE_GAIN, last("25", 10)).weight());
        assertKg("30", next(weighted(PLATES), Goal.MUSCLE_GAIN, last("30", 12)).weight()); // keine höhere Stufe
    }

    // ---- Fettabbau 3 × 15 / Gesundheit 2 × 15: Grenzen 18 / 15 / 12 ----

    @ParameterizedTest
    @CsvSource({"FAT_LOSS", "HEALTH"})
    void enduranceProgression(Goal goal) {
        assertKg("27.5", next(weighted(PLATES), goal, last("25", 18)).weight());
        assertKg("27.5", next(weighted(PLATES), goal, last("25", 15)).weight());
        assertKg("25", next(weighted(PLATES), goal, last("25", 13)).weight());
        assertKg("25", next(weighted(PLATES), goal, last("25", 12)).weight());
        assertKg("22.5", next(weighted(PLATES), goal, last("25", 11)).weight());
        assertKg("20", next(weighted(PLATES), goal, last("20", 8)).weight());
        assertEquals(15, next(weighted(PLATES), goal, last("25", 13)).repTarget());
    }

    // ---- Lange Pause ----

    @Test void longPauseReducesByAboutTenPercent() {
        var s = Progression.next(weighted(ONE_KG), Goal.MUSCLE_GAIN, last("40", 12),
                DAY.plusDays(21), MAN);
        assertKg("36", s.weight());
        assertEquals(10, s.repTarget());
    }

    @Test void shortBreakDoesNotReduce() {
        var s = Progression.next(weighted(ONE_KG), Goal.MUSCLE_GAIN, last("40", 9),
                DAY.plusDays(20), MAN);
        assertKg("40", s.weight());
    }

    // ---- Körpergewicht ----

    @Test void bodyweightRepsAndVariants() {
        var e = bodyweight("easier", "harder");
        assertEquals(10, next(e, Goal.MUSCLE_GAIN, last(null, 9)).repTarget());
        assertEquals(11, next(e, Goal.MUSCLE_GAIN, last(null, 10)).repTarget());
        assertEquals(14, next(e, Goal.MUSCLE_GAIN, last(null, 13)).repTarget());
        assertEquals(20, next(e, Goal.MUSCLE_GAIN, last(null, 25)).repTarget());
        assertNull(next(e, Goal.MUSCLE_GAIN, last(null, 9)).weight());
        assertEquals(Progression.VariantMove.HARDER,
                Progression.variantMove(e, Goal.MUSCLE_GAIN, last(null, 12)));
        assertEquals(Progression.VariantMove.STAY,
                Progression.variantMove(e, Goal.MUSCLE_GAIN, last(null, 11)));
        assertEquals(Progression.VariantMove.EASIER,
                Progression.variantMove(e, Goal.MUSCLE_GAIN, last(null, 7)));
        assertEquals(Progression.VariantMove.STAY,
                Progression.variantMove(bodyweight(null, null), Goal.MUSCLE_GAIN, last(null, 5)));
    }

    // ---- Unterstützte Übungen: mehr Gewicht = mehr Hilfe ----

    @Test void assistedProgressionReducesSupport() {
        assertKg("35", next(assisted(), Goal.MUSCLE_GAIN, last("40", 12)).weight()); // 40 × 0,925 = 37 → 35
        assertKg("35", next(assisted(), Goal.MUSCLE_GAIN, last("40", 10)).weight()); // eine Stufe weniger Hilfe
        assertKg("40", next(assisted(), Goal.MUSCLE_GAIN, last("40", 9)).weight());
        assertKg("40", next(assisted(), Goal.MUSCLE_GAIN, last("40", 6)).weight());  // keine höhere Stufe
        assertKg("35", next(assisted(), Goal.MUSCLE_GAIN, last("30", 6)).weight());
    }

    // ---- Bestleistung: Abschnitt 6 ----

    @Test void comparisonValueExamples() {
        assertEquals(63.33, Performance.estimate(new BigDecimal("50"), 8), 0.01);
        assertEquals(63.0, Performance.estimate(new BigDecimal("45"), 12), 0.0001);
        assertEquals(66.67, Performance.estimate(new BigDecimal("50"), 10), 0.01);
        var r50x8 = new Performance.Result(new BigDecimal("50"), 8);
        var r45x12 = new Performance.Result(new BigDecimal("45"), 12);
        var r50x10 = new Performance.Result(new BigDecimal("50"), 10);
        assertTrue(Performance.better(LoadType.TOTAL, r50x8, r45x12));
        assertFalse(Performance.better(LoadType.TOTAL, r45x12, r50x8));
        assertTrue(Performance.better(LoadType.TOTAL, r50x10, r50x8));
        // Gleichstand: bisherige Bestleistung bleibt
        assertFalse(Performance.better(LoadType.TOTAL, r50x8, r50x8));
        assertTrue(Performance.better(LoadType.TOTAL, r50x8, null));
    }

    @Test void bodyweightAndAssistedComparison() {
        assertTrue(Performance.better(LoadType.BODYWEIGHT,
                new Performance.Result(null, 12), new Performance.Result(null, 11)));
        assertFalse(Performance.better(LoadType.BODYWEIGHT,
                new Performance.Result(null, 11), new Performance.Result(null, 11)));
        assertTrue(Performance.better(LoadType.ASSISTED,
                new Performance.Result(new BigDecimal("30"), 6), new Performance.Result(new BigDecimal("35"), 12)));
        assertTrue(Performance.better(LoadType.ASSISTED,
                new Performance.Result(new BigDecimal("30"), 8), new Performance.Result(new BigDecimal("30"), 6)));
    }

    // ---- Ausgangsvorschlag ----

    @Test void startWeightIsAvailableStepAndPersonalised() {
        var e = weighted(ONE_KG);   // 0,12 × 80 kg = 9,6 → 9 kg pro Hand
        assertKg("9", StartWeight.suggest(e, MAN));
        var woman = new StartWeight.Person(25, Gender.FEMALE, 165, new BigDecimal("60"),
                FitnessLevel.BEGINNER, Goal.MUSCLE_GAIN);
        assertKg("4", StartWeight.suggest(e, woman));   // 60 × 0,12 × 0,65 = 4,68
        var advanced = new StartWeight.Person(25, Gender.MALE, 180, new BigDecimal("80"),
                FitnessLevel.ADVANCED, Goal.MUSCLE_GAIN);
        assertKg("13", StartWeight.suggest(e, advanced));   // × 1,4 = 13,44
        var health = new StartWeight.Person(65, Gender.MALE, 180, new BigDecimal("80"),
                FitnessLevel.BEGINNER, Goal.HEALTH);
        assertKg("6", StartWeight.suggest(e, health));   // × 0,8 × 0,8 = 6,1
        assertNull(StartWeight.suggest(bodyweight(null, null), MAN));
    }

    @Test void bmiAboveTwentyFiveCountsOnlyHalfOfTheExcess() {
        // 180 cm, 120 kg: Referenz 81 kg bei BMI 25 → 81 + 19,5 = 100,5 kg wirksam
        assertEquals(0, new BigDecimal("100.5").compareTo(
                StartWeight.effectiveMass(180, new BigDecimal("120")).stripTrailingZeros()));
        assertEquals(0, new BigDecimal("80").compareTo(StartWeight.effectiveMass(180, new BigDecimal("80"))));
    }

    @Test void assistedStartGivesMoreHelpToWeakerPeople() {
        var man = StartWeight.suggest(assisted(), MAN);            // 48 → 40 (größte Stufe)
        var woman = StartWeight.suggest(assisted(), new StartWeight.Person(25, Gender.FEMALE, 165,
                new BigDecimal("60"), FitnessLevel.BEGINNER, Goal.MUSCLE_GAIN));
        assertTrue(man.compareTo(woman) <= 0);
    }

    // ---- Wochenvorlage ----

    @Test void templateCoversEveryGroupAtLeastOncePerWeekAndMajorGroupsTwice() {
        var counts = new java.util.HashMap<String, Integer>();
        for (int day = 0; day < 3; day++) {
            var slots = WeekTemplate.slots(day, 5);
            assertEquals(5, slots.size());
            assertEquals(5, new HashSet<>(slots).size(), "keine Gruppe doppelt am Tag");
            slots.forEach(g -> counts.merge(g, 1, Integer::sum));
        }
        assertTrue(counts.keySet().containsAll(WeekTemplate.MUSCLE_GROUPS));
        for (String major : java.util.List.of("chest", "back", "quads", "shoulders", "core"))
            assertTrue(counts.get(major) >= 2, major);
        assertEquals(5, WeekTemplate.exercisesPerSession(FitnessLevel.BEGINNER));
        assertEquals(6, WeekTemplate.exercisesPerSession(FitnessLevel.ADVANCED));
        assertEquals(7, WeekTemplate.slots(0, 7).size());
    }
}
