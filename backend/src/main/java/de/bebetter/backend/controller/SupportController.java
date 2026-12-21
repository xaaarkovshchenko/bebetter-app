package de.bebetter.backend.controller;

import de.bebetter.backend.service.SupportService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Problem melden oder Wunsch äußern (Kachel in den Einstellungen); landet im Admin unter „Support“. */
@RestController
public class SupportController {

    public record SupportRequest(String type, String message) {}

    private final SupportService support;

    public SupportController(SupportService support) {
        this.support = support;
    }

    @PostMapping("/account/support")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> send(@AuthenticationPrincipal Jwt jwt, @RequestBody SupportRequest request) {
        support.submit(Long.valueOf(jwt.getSubject()), request.type(), request.message());
        return Map.of("message", "Message sent.");
    }
}
