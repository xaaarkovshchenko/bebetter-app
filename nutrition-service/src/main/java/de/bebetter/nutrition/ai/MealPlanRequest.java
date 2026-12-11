package de.bebetter.nutrition.ai;

import de.bebetter.nutrition.domain.Allergen;
import de.bebetter.nutrition.domain.Diet;
import de.bebetter.nutrition.domain.Macros;
import de.bebetter.nutrition.domain.MealSlot;
import java.util.List;
import java.util.Set;

/**
 * Alles, was ein KI-Anbieter für einen Tagesplan bekommt. Absichtlich ohne Name, E-Mail oder ID:
 * nur Ziele, Ernährungsform, Unverträglichkeiten und Abneigungen dieses einen Nutzers.
 * variation sorgt dafür, dass ein neu erstellter Plan anders aussieht als der vorige.
 */
public record MealPlanRequest(Macros dailyTargets, List<SlotTarget> slots, String goal, Diet diet,
                              Set<Allergen> allergies, List<String> dislikes, int variation) {

    public record SlotTarget(MealSlot slot, Macros target) {
    }
}
