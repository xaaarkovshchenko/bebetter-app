package de.bebetter.backend.photos;

import java.util.List;

/**
 * Antwort der Bildersuche. Namensnennung ist Pflicht (Pexels-Richtlinien): Fotograf mit Link
 * und Link zu Pexels müssen im Frontend sichtbar sein.
 */
public record PhotoResponse(String query, List<Photo> photos, String providerName, String providerUrl) {

    public record Photo(long id, String alt, int width, int height, String avgColor,
                        String small, String medium, String large,
                        String photographer, String photographerUrl, String pexelsUrl) {
    }
}
