package de.bebetter.nutrition.domain;

/**
 * Berechnete Tagesziele mit den Zwischenschritten, damit der Nutzer sie nachvollziehen kann.
 * bmr = Grundumsatz, activityFactor = Faktor aus Alltag + Trainingstagen,
 * maintenance = Erhaltungsbedarf, goalAdjustment = Zu-/Abschlag in Prozent je Ziel.
 */
public record Targets(Macros daily, int bmr, double activityFactor, int maintenance,
                      int goalAdjustmentPercent, String goal, double proteinPerKg) {
}
