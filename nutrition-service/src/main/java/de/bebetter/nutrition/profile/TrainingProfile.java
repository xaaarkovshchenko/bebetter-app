package de.bebetter.nutrition.profile;

import java.math.BigDecimal;

/**
 * Die Werte aus dem Trainingsprofil des Haupt-Backends, die der Ernährungsdienst braucht.
 * Der Dienst speichert sie nicht, sondern liest sie bei jedem Aufruf neu.
 */
public record TrainingProfile(int age, String gender, int heightCm, BigDecimal weightKg, String goal,
                              int trainingDaysPerWeek) {
}
