package de.bebetter.backend.catalog;

/** Bedeutung der Gewichtsangabe einer Übung. */
public enum LoadType {
    /** Gesamtgewicht (Langhantel inkl. Stange, Maschine, eine Kurzhantel, Kettlebell). */
    TOTAL,
    /** Gewicht pro Hantel bzw. pro Seite (zwei Kurzhanteln, zwei Kabel). */
    PER_HAND,
    /** Ohne Zusatzgewicht: Fortschritt über Wiederholungen und Varianten. */
    BODYWEIGHT,
    /** Unterstützte Übung: mehr eingestelltes Gewicht = mehr Hilfe = leichter. */
    ASSISTED;

    public boolean weighted() {
        return this == TOTAL || this == PER_HAND;
    }
}
