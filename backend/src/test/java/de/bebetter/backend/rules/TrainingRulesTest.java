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

    static Progression.Last last(String kg, int reps, boolean all) {
        return new Progression.Last(kg == null ? null : new BigDecimal(kg), reps, all, DAY);
    }

    static Progression.Suggestion next(CatalogEntry e, Goal goal, Progression.Last last) {
        return Progression.next(e, goal, last, DAY.plusWeeks(1), MAN);
    }

    static void assertKg(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), expected + " != " + actual);
    }

    // ---- Sätze und Wiederholungen ----

    @Test void repSchemePerGoal() {
        assertEquals(new RepScheme(3, 8, 12), RepScheme.of(Goal.MUSCLE_GAIN));
        assertEquals(new RepScheme(3, 12, 15), RepScheme.of(Goal.FAT_LOSS));
        assertEquals(new RepScheme(2, 12, 15), RepScheme.of(Goal.HEALTH));
    }

    // ---- Muskelaufbau: Beispiele aus Abschnitt 7 (1-kg-Schritte) ----

    @ParameterizedTest
    @CsvSource({"10,11", "25,27", "40,42"})
    void muscleGainFivePercentRoundedUpToWholeKg(String from, String to) {
        var s = next(weighted(ONE_KG), Goal.MUSCLE_GAIN, last(from, 12, true));
        assertKg(to, s.weight());
        assertEquals(8, s.repTarget());
    }

    @Test void muscleGainRoundsUpToNextAvailablePlateStep() {
        // 20 kg + 5 % = 21 kg → nächste verfügbare Stufe 22,5 kg (Abschnitt 9)
        var s = next(weighted(PLATES), Goal.MUSCLE_GAIN, last("20", 12, true));
        assertKg("22.5", s.weight());
    }

    @Test void muscleGainBiggerJumpOnlyAfterTopInAllSets() {
        var s = next(weighted(PLATES), Goal.MUSCLE_GAIN, last("20", 12, false));
        assertKg("20", s.weight());
        assertEquals(12, s.repTarget());
    }

    @Test void muscleGainNoHigherStepKeepsWeight() {
        var s = next(weighted(PLATES), Goal.MUSCLE_GAIN, last("30", 12, true));
        assertKg("30", s.weight());
        assertEquals(12, s.repTarget());
    }

    @Test void muscleGainInsideRangeAddsRepetition() {
        var s = next(weighted(ONE_KG), Goal.MUSCLE_GAIN, last("20", 9, false));
        assertKg("20", s.weight());
        assertEquals(10, s.repTarget());
    }

    @Test void muscleGainBelowRangeOneStepDownFromActualWeight() {
        var s = next(weighted(ONE_KG), Goal.MUSCLE_GAIN, last("20", 6, false));
        assertKg("19", s.weight());
        assertEquals(8, s.repTarget());
    }

    @Test void baseIsActualWeightEvenIfTargetWasMissed() {
        // Vorgabe war z. B. 25 kg, tatsächlich 22 kg × 10 → Grundlage 22 kg
        var s = next(weighted(ONE_KG), Goal.MUSCLE_GAIN, last("22", 10, false));
        assertKg("22", s.weight());
        assertEquals(11, s.repTarget());
    }

    // ---- Fettabbau / Gesundheit: Abschnitt 8 ----

    @ParameterizedTest
    @CsvSource({"FAT_LOSS", "HEALTH"})
    void enduranceProgression(Goal goal) {
        var keep = next(weighted(PLATES), goal, last("25", 13, false));
        assertKg("25", keep.weight());
        assertEquals(14, keep.repTarget());

        var capped = next(weighted(PLATES), goal, last("25", 14, false));
        assertEquals(15, capped.repTarget());

        var confirm = next(weighted(PLATES), goal, last("25", 15, false));
        assertKg("25", confirm.weight());
        assertEquals(15, confirm.repTarget());

        var up = next(weighted(PLATES), goal, last("25", 15, true));
        assertKg("27.5", up.weight());
        assertEquals(12, up.repTarget());

        var down = next(weighted(PLATES), goal, last("25", 10, false));
        assertKg("22.5", down.weight());
        assertEquals(12, down.repTarget());

        var lowest = next(weighted(PLATES), goal, last("20", 8, false));
        assertKg("20", lowest.weight());
        assertEquals(12, lowest.repTarget());
    }

    // ---- Lange Pause ----

    @Test void longPauseReducesByAboutTenPercent() {
        var s = Progression.next(weighted(ONE_KG), Goal.MUSCLE_GAIN, last("40", 12, true),
                DAY.plusDays(21), MAN);
        assertKg("36", s.weight());
        assertEquals(8, s.repTarget());
    }

    @Test void shortBreakDoesNotReduce() {
        var s = Progression.next(weighted(ONE_KG), Goal.MUSCLE_GAIN, last("40", 10, false),
                DAY.plusDays(20), MAN);
        assertKg("40", s.weight());
    }

    // ---- Körpergewicht: Abschnitt 10 ----

    @Test void bodyweightRepsAndVariants() {
        var e = bodyweight("easier", "harder");
        assertEquals(10, next(e, Goal.MUSCLE_GAIN, last(null, 9, false)).repTarget());
        assertEquals(12, next(e, Goal.MUSCLE_GAIN, last(null, 13, false)).repTarget());
        assertNull(next(e, Goal.MUSCLE_GAIN, last(null, 9, false)).weight());
        assertEquals(Progression.VariantMove.HARDER,
                Progression.variantMove(e, Goal.MUSCLE_GAIN, last(null, 12, true)));
        assertEquals(Progression.VariantMove.STAY,
                Progression.variantMove(e, Goal.MUSCLE_GAIN, last(null, 12, false)));
        assertEquals(Progression.VariantMove.EASIER,
                Progression.variantMove(e, Goal.MUSCLE_GAIN, last(null, 5, false)));
        assertEquals(Progression.VariantMove.STAY,
                Progression.variantMove(bodyweight(null, null), Goal.MUSCLE_GAIN, last(null, 5, false)));
    }

    // ---- Unterstützte Übungen: mehr Gewicht = mehr Hilfe ----

    @Test void assistedProgressionReducesSupport() {
        var less = next(assisted(), Goal.MUSCLE_GAIN, last("40", 12, true));
        assertKg("35", less.weight());   // 40 × 0,95 = 38 → abgerundet 35
        var more = next(assisted(), Goal.MUSCLE_GAIN, last("40", 6, false));
        assertKg("40", more.weight());   // keine höhere Stufe
        var moreHelp = next(assisted(), Goal.MUSCLE_GAIN, last("30", 6, false));
        assertKg("35", moreHelp.weight());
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
