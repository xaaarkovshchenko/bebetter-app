package de.bebetter.backend.dto;

import java.time.LocalDate;

/** Geschätzter Trainingsverbrauch eines Tages (MET-Schätzung); kcal null ohne Körpergewicht im Profil. */
public record CalorieDay(LocalDate date, Integer kcal, int exercises) {}
