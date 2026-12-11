package de.bebetter.nutrition.domain;

import java.util.List;

/**
 * Schätzung zu einem Essensfoto. Wird nicht gespeichert: Der Nutzer prüft und korrigiert sie,
 * erst dann landet sie im Tagebuch. confidence: low, medium oder high.
 */
public record PhotoEstimate(String dish, List<Item> items, Macros total, String confidence, String note) {

    public record Item(String name, int grams, Macros macros) {
    }
}
