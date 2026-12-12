package de.bebetter.nutrition.service;

import de.bebetter.nutrition.domain.DailyActivity;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.Targets;
import de.bebetter.nutrition.profile.TrainingProfile;
import org.springframework.stereotype.Component;

/**
 * Rechnet die Tagesziele selbst aus (die KI bekommt sie nur vorgegeben):
 * 1. Grundumsatz nach Mifflin-St Jeor: 10 × kg + 6,25 × cm − 5 × Alter + 5 (männlich) bzw. −161 (weiblich);
 *    bei "divers" der Mittelwert −78.
 * 2. Aktivitätsfaktor: Alltag (sitzend 1,2 · gemischt 1,375 · körperlich 1,55) + 0,05 je Trainingstag, höchstens 1,9.
 * 3. Ziel: Fettabbau −20 %, Muskelaufbau +10 %, Gesundheit ±0; nie unter dem Grundumsatz und nie unter 1.200 kcal.
 * 4. Protein je kg: Fettabbau 2,0 · Muskelaufbau 1,8 · Gesundheit 1,6; bei BMI über 27 zählt das Gewicht bei BMI 27.
 *    Fett 25 % der Energie, Kohlenhydrate der Rest.
 */
@Component
public class TargetCalculator {

    static final int MIN_KCAL = 1200;

    public Targets calculate(TrainingProfile p, DailyActivity activity) {
        double weight = p.weightKg().doubleValue();
        double bmr = 10 * weight + 6.25 * p.heightCm() - 5 * p.age() + genderOffset(p.gender());
        double factor = Math.min(1.9, base(activity) + 0.05 * Math.max(0, p.trainingDaysPerWeek()));
        factor = Math.round(factor * 1000) / 1000.0;
        int maintenance = (int) Math.round(bmr * factor);
        int adjustment = goalAdjustment(p.goal());
        double kcal = maintenance * (1 + adjustment / 100.0);
        kcal = Math.max(kcal, Math.max(bmr, MIN_KCAL));
        int kcalRounded = (int) (Math.round(kcal / 10.0) * 10);

        double heightM = p.heightCm() / 100.0;
        double proteinWeight = Math.min(weight, 27 * heightM * heightM);
        double perKg = proteinPerKg(p.goal());
        int protein = (int) Math.round(proteinWeight * perKg);
        int fat = (int) Math.round(kcalRounded * 0.25 / 9);
        int carbs = (int) Math.max(0, Math.round((kcalRounded - protein * 4 - fat * 9) / 4.0));

        return new Targets(new Macros(kcalRounded, protein, carbs, fat), (int) Math.round(bmr), factor,
                maintenance, adjustment, p.goal(), perKg);
    }

    private static double genderOffset(String gender) {
        return switch (gender == null ? "" : gender.toLowerCase()) {
            case "male" -> 5;
            case "female" -> -161;
            default -> -78;
        };
    }

    private static double base(DailyActivity activity) {
        return switch (activity) {
            case SEDENTARY -> 1.2;
            case MODERATE -> 1.375;
            case ACTIVE -> 1.55;
        };
    }

    static int goalAdjustment(String goal) {
        return switch (goal == null ? "" : goal) {
            case "fat_loss" -> -20;
            case "muscle_gain" -> 10;
            default -> 0;
        };
    }

    static double proteinPerKg(String goal) {
        return switch (goal == null ? "" : goal) {
            case "fat_loss" -> 2.0;
            case "muscle_gain" -> 1.8;
            default -> 1.6;
        };
    }
}
