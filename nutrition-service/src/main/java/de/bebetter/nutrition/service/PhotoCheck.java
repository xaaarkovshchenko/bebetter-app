package de.bebetter.nutrition.service;

import de.bebetter.nutrition.web.ApiException;
import org.springframework.http.HttpStatus;

/** Prüft, ob die hochgeladene Datei wirklich ein JPEG-, PNG- oder WebP-Bild ist (an den ersten Bytes). */
public final class PhotoCheck {

    static final int MAX_BYTES = 5 * 1024 * 1024;

    private PhotoCheck() {
    }

    public static String mimeType(byte[] data, String declared) {
        if (data == null || data.length < 12)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please choose a photo.");
        if (data.length > MAX_BYTES)
            throw new ApiException(HttpStatus.BAD_REQUEST, "The photo is too large (max. 5 MB).");
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8) return "image/jpeg";
        if ((data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') return "image/png";
        if (data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') return "image/webp";
        throw new ApiException(HttpStatus.BAD_REQUEST, "Please upload a JPEG, PNG or WebP photo.");
    }
}
