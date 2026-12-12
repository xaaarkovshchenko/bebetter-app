package de.bebetter.nutrition;

import static org.assertj.core.api.Assertions.assertThat;

import de.bebetter.nutrition.domain.DailyActivity;
import de.bebetter.nutrition.domain.Targets;
import de.bebetter.nutrition.profile.TrainingProfile;
import de.bebetter.nutrition.service.TargetCalculator;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TargetCalculatorTest {

    private final TargetCalculator calculator = new TargetCalculator();

    @Test
    void muscleGainAddsTenPercentOnMaintenance() {
        // 30 Jahre, 180 cm, 80 kg, männlich, 3 Trainingstage, Alltag gemischt
        Targets t = calculator.calculate(
                new TrainingProfile(30, "male", 180, new BigDecimal("80.0"), "muscle_gain", 3),
                DailyActivity.MODERATE);

        assertThat(t.bmr()).isEqualTo(1780);
        assertThat(t.activityFactor()).isEqualTo(1.525);
        assertThat(t.maintenance()).isEqualTo(2715);
        assertThat(t.goalAdjustmentPercent()).isEqualTo(10);
        assertThat(t.daily().kcal()).isEqualTo(2990);
        assertThat(t.daily().proteinG()).isEqualTo(144);
        assertThat(t.daily().fatG()).isEqualTo(83);
        assertThat(t.daily().carbsG()).isEqualTo(417);
    }

    @Test
    void fatLossNeverGoesBelowBasalRateOrMinimum() {
        // 60 Jahre, 155 cm, 50 kg, weiblich, kein Training: Defizit würde unter den Grundumsatz fallen
        Targets t = calculator.calculate(
                new TrainingProfile(60, "female", 155, new BigDecimal("50.0"), "fat_loss", 0),
                DailyActivity.SEDENTARY);

        assertThat(t.bmr()).isEqualTo(1008);
        assertThat(t.daily().kcal()).isEqualTo(1200);
        assertThat(t.daily().proteinG()).isEqualTo(100);
    }

    @Test
    void proteinUsesWeightAtBmi27ForHighBodyWeight() {
        Targets t = calculator.calculate(
                new TrainingProfile(40, "diverse", 170, new BigDecimal("120.0"), "health", 2),
                DailyActivity.ACTIVE);

        // 27 × 1,70² = 78,03 kg × 1,6 g
        assertThat(t.daily().proteinG()).isEqualTo(125);
        assertThat(t.goalAdjustmentPercent()).isZero();
        assertThat(t.activityFactor()).isEqualTo(1.65);
    }
}
