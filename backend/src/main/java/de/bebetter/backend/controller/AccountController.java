package de.bebetter.backend.controller;

import de.bebetter.backend.dto.AccountRequests;
import de.bebetter.backend.dto.AccountResponse;
import de.bebetter.backend.dto.MessageResponse;
import de.bebetter.backend.dto.PasswordChangedResponse;
import de.bebetter.backend.security.TokenBlocklist;
import de.bebetter.backend.security.TokenService;
import de.bebetter.backend.service.AccountService;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Konto und Einstellungen des angemeldeten Nutzers (Profil- und Settings-Seite). */
@RestController
public class AccountController {

    private final AccountService accounts;
    private final TokenBlocklist blocklist;
    private final TokenService tokens;

    public AccountController(AccountService accounts, TokenBlocklist blocklist, TokenService tokens) {
        this.accounts = accounts;
        this.blocklist = blocklist;
        this.tokens = tokens;
    }

    private static Long id(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    @GetMapping("/account")
    public AccountResponse load(@AuthenticationPrincipal Jwt jwt) {
        return accounts.load(id(jwt));
    }

    @PutMapping("/account")
    public AccountResponse update(@AuthenticationPrincipal Jwt jwt,
                                  @RequestBody(required = false) AccountRequests.Details request) {
        return accounts.updateDetails(id(jwt), request);
    }

    @PutMapping("/account/password")
    public PasswordChangedResponse password(@AuthenticationPrincipal Jwt jwt,
                                            @RequestBody(required = false) AccountRequests.Password request) {
        var user = accounts.changePassword(id(jwt), request);
        // Alle alten Tokens (auch dieses) sind jetzt ungültig; dieses Gerät bleibt mit einem neuen angemeldet
        return new PasswordChangedResponse("Password changed.", tokens.create(user), tokens.validitySeconds());
    }

    @PutMapping("/account/settings")
    public AccountResponse settings(@AuthenticationPrincipal Jwt jwt,
                                    @RequestBody(required = false) AccountRequests.Settings request) {
        return accounts.updateSettings(id(jwt), request);
    }

    @PutMapping("/account/avatar")
    public AccountResponse avatar(@AuthenticationPrincipal Jwt jwt,
                                  @RequestBody(required = false) AccountRequests.Avatar request) {
        return accounts.updateAvatar(id(jwt), request);
    }

    @GetMapping("/account/export")
    public Map<String, Object> export(@AuthenticationPrincipal Jwt jwt) {
        return accounts.export(id(jwt));
    }

    /** Passwort prüfen, bevor die Ernährungsdaten im anderen Dienst gelöscht werden. */
    @PostMapping("/account/password-check")
    public MessageResponse check(@AuthenticationPrincipal Jwt jwt,
                                 @RequestBody(required = false) AccountRequests.Confirm request) {
        accounts.checkPassword(id(jwt), request);
        return new MessageResponse("Password confirmed.");
    }

    @DeleteMapping("/account")
    public MessageResponse delete(@AuthenticationPrincipal Jwt jwt,
                                  @RequestBody(required = false) AccountRequests.Confirm request) {
        accounts.delete(id(jwt), request);
        blocklist.block(jwt.getId(), jwt.getExpiresAt());
        return new MessageResponse("Account deleted.");
    }
}
