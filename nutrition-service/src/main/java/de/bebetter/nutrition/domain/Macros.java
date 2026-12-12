package de.bebetter.nutrition.domain;

// Energie und Makronährstoffe (ganze kcal bzw. Gramm)
public record Macros(int kcal, int proteinG, int carbsG, int fatG) {

    public static final Macros ZERO = new Macros(0, 0, 0, 0);

    public Macros plus(Macros other) {
        return new Macros(kcal + other.kcal, proteinG + other.proteinG, carbsG + other.carbsG, fatG + other.fatG);
    }
}
