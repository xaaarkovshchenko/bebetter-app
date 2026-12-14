package de.bebetter.backend.controller;

import de.bebetter.backend.dto.BodyResponses;
import de.bebetter.backend.service.BodyService;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Körpergewicht und Fortschrittsfotos des angemeldeten Nutzers (nur eigene Daten). */
@RestController
public class BodyController {

    private final BodyService body;

    public BodyController(BodyService body) {
        this.body = body;
    }

    private static Long id(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    @GetMapping("/body/weights")
    public BodyResponses.Weights weights(@AuthenticationPrincipal Jwt jwt) {
        return body.weights(id(jwt));
    }

    @PutMapping("/body/weights/today")
    public BodyResponses.Weights log(@AuthenticationPrincipal Jwt jwt,
                                     @RequestBody(required = false) BodyResponses.WeightRequest request) {
        return body.logWeight(id(jwt), request);
    }

    @DeleteMapping("/body/weights/{date}")
    public BodyResponses.Weights delete(@AuthenticationPrincipal Jwt jwt,
                                        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return body.deleteWeight(id(jwt), date);
    }

    @PutMapping("/body/goal-weight")
    public BodyResponses.Weights goal(@AuthenticationPrincipal Jwt jwt,
                                      @RequestBody(required = false) BodyResponses.GoalRequest request) {
        return body.setGoal(id(jwt), request);
    }

    @GetMapping("/body/photos")
    public BodyResponses.Photos photos(@AuthenticationPrincipal Jwt jwt) {
        return body.photos(id(jwt));
    }

    @GetMapping("/body/photos/{date}")
    public BodyResponses.FullPhoto photo(@AuthenticationPrincipal Jwt jwt,
                                         @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return body.photo(id(jwt), date);
    }

    @PutMapping("/body/photos/today")
    public BodyResponses.Photos save(@AuthenticationPrincipal Jwt jwt,
                                     @RequestBody(required = false) BodyResponses.PhotoRequest request) {
        return body.savePhoto(id(jwt), request);
    }

    @DeleteMapping("/body/photos/{date}")
    public BodyResponses.Photos deletePhoto(@AuthenticationPrincipal Jwt jwt,
                                            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return body.deletePhoto(id(jwt), date);
    }
}
