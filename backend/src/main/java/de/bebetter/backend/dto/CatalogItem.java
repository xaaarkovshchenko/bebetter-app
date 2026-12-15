package de.bebetter.backend.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Eine Übung im Katalog.
 * fits = passt zu Ausstattung und Level des Profils; weight/repTarget = persönlicher Vorschlag
 * (null, wenn die Übung nicht passt). today = Übung im heutigen Training, die durch diese
 * ersetzt werden kann (null, wenn kein Tausch möglich ist); inToday = steht schon im heutigen Training.
 * locked = Fortgeschrittenen-Übung, die einem Anfänger (noch) nicht vorgeschlagen wird, obwohl die
 * Ausstattung passt (im Katalog gestrichelt dargestellt).
 */
public record CatalogItem(String exerciseId, String name, String muscleGroup, String equipment,
                          String loadType, boolean advancedOnly, List<String> goals,
                          String imageUrl, List<String> instructions, boolean favorite,
                          boolean fits, BigDecimal weight, Integer repTarget,
                          ResultDto best, ResultDto last, TodaySlot today, boolean inToday,
                          boolean locked) {

    public record TodaySlot(Long planExerciseId, String exerciseId, String name) {}
}
