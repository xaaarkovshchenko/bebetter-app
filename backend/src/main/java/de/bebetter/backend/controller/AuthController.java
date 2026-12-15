package de.bebetter.backend.controller;

import de.bebetter.backend.dto.LoginRequest;
import de.bebetter.backend.dto.LoginResponse;
import de.bebetter.backend.dto.MessageResponse;
import de.bebetter.backend.dto.RegistrationRequest;
import de.bebetter.backend.dto.RegistrationResponse;
import de.bebetter.backend.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
//KI-Log Nr. 11
@RestController
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/users")
    public RegistrationResponse register(@RequestBody(required = false) RegistrationRequest request,
                                         HttpServletRequest http) {
        // Hinter dem Proxy des Hosters liefert getRemoteAddr dank X-Forwarded-For die echte Adresse (Profil prod)
        return authService.register(request, http.getRemoteAddr());
    }

    @PostMapping("/auth")
    public LoginResponse login(@RequestBody(required = false) LoginRequest request, HttpServletRequest http) {
        return authService.login(request, http.getRemoteAddr());
    }

    /**
     * Prüft ein Token (gültig, nicht abgemeldet, Konto existiert, Passwort seitdem nicht geändert).
     * Kommt die Anfrage hier an, hat der JwtDecoder das alles schon geprüft. Nutzt der Ernährungsdienst.
     */
    @GetMapping("/auth/check")
    public MessageResponse check() {
        return new MessageResponse("Token is valid.");
    }

    @DeleteMapping("/auth")
    public MessageResponse logout(@AuthenticationPrincipal Jwt jwt) {
        return authService.logout(jwt);
    }
}