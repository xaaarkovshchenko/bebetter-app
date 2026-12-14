package de.bebetter.backend.photos;

import de.bebetter.backend.web.ErrorResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Bildersuche (Pexels) für eingeloggte Nutzer; nur auf Nutzeraktion aus dem Frontend. */
@RestController
public class PhotoController {

    private final PexelsPhotoSearch search;

    public PhotoController(PexelsPhotoSearch search) {
        this.search = search;
    }

    @GetMapping("/photos/search")
    public PhotoResponse search(@RequestParam(defaultValue = "") String query,
                                @RequestParam(defaultValue = "12") int perPage,
                                @RequestParam(required = false) String orientation) {
        return search.search(query, perPage, orientation);
    }

    @ExceptionHandler(PhotoSearchException.class)
    ResponseEntity<ErrorResponse> handle(PhotoSearchException ex) {
        return ResponseEntity.status(ex.getStatus()).body(ErrorResponse.of(ex.getMessage()));
    }
}
