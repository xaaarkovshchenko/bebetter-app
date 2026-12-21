package de.bebetter.backend.dto;

import java.time.LocalDate;

/**
 * Detailseite eines Kontos im Adminbereich. Nur Kennzahlen, keine Gesundheitsdaten (Gewicht, Fotos)
 * und keine Passwort-Hashes oder Tokens. level ist null, solange noch kein Profil angelegt ist.
 */
public record AdminUserDetail(Long userId, String name, String email, LocalDate registeredAt, String role,
                              boolean canSimulate, boolean suspended, String level, long planWeeks,
                              long workouts, LocalDate lastWorkout) {}
