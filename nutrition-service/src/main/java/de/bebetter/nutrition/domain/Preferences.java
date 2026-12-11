package de.bebetter.nutrition.domain;

import java.util.Set;

// Ernährungsvorlieben eines Nutzers
public record Preferences(Diet diet, Set<Allergen> allergies, String dislikes, int mealsPerDay,
                          DailyActivity dailyActivity) {
}
