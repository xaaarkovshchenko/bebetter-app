package de.bebetter.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Körpergewicht-Verlauf und Fortschrittsfotos der Profilseite. */
public final class BodyResponses {

    private BodyResponses() {
    }

    /** entries: älteste zuerst. goalWeight: optionales Zielgewicht. goal: Trainingsziel (für die Farbe). */
    public record Weights(LocalDate today, List<Weight> entries, BigDecimal goalWeight, String goal) {}

    public record Weight(LocalDate date, BigDecimal weight) {}

    /** Album: neueste zuerst, nur Vorschaubilder (data-URL). */
    public record Photos(LocalDate today, List<Photo> photos) {}

    public record Photo(LocalDate date, String thumbnail) {}

    /** Ein Foto in voller Größe (data-URL). */
    public record FullPhoto(LocalDate date, String image) {}

    public record WeightRequest(BigDecimal weight) {}

    public record GoalRequest(BigDecimal goalWeight) {}

    /** image: data-URL (JPEG, höchstens 1080 px); thumbnail: data-URL (JPEG, klein). */
    public record PhotoRequest(String image, String thumbnail) {}
}
