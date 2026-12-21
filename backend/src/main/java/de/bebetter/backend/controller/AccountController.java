package de.bebetter.backend.controller;

import de.bebetter.backend.dto.AccountRequests;
import de.bebetter.backend.dto.AccountResponse;
import de.bebetter.backend.dto.MessageResponse;
import de.bebetter.backend.dto.PasswordChangedResponse;
import de.bebetter.backend.security.TokenBlocklist;
import de.bebetter.backend.security.TokenService;
import de.bebetter.backend.service.AccountService;
import de.bebetter.backend.service.LegalConsents;
import de.bebetter.backend.validation.RegistrationRules;
import de.bebetter.backend.web.InvalidInputException;
import java.time.Clock;
import java.time.OffsetDateTime;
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
    private final de.bebetter.backend.service.AdminAccessService adminAccess;
    private final de.bebetter.backend.repository.UserRepository users;

    private final LegalConsents consents;
    private final Clock clock;

    public AccountController(AccountService accounts, TokenBlocklist blocklist, TokenService tokens,
                             LegalConsents consents, Clock clock,
                             de.bebetter.backend.service.AdminAccessService adminAccess,
                             de.bebetter.backend.repository.UserRepository users) {
        this.accounts = accounts;
        this.blocklist = blocklist;
        this.tokens = tokens;
        this.consents = consents;
        this.clock = clock;
        this.adminAccess = adminAccess;
        this.users = users;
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

    /**
     * Einmal-Token für Sub-Admins: „Admin-Bereich öffnen“ in den Einstellungen. Das normale App-Token
     * wird nicht verbraucht (der Adminbereich sperrt das übergebene Token nach einmaliger Nutzung).
     */
    @PostMapping("/account/admin-token")
    public java.util.Map<String, String> adminToken(@AuthenticationPrincipal Jwt jwt) {
        var user = users.findById(id(jwt)).orElseThrow(() -> new de.bebetter.backend.web.ApiException("User not found."));
        if (user.isAdmin() || !adminAccess.isSubAdmin(user.getId()))
            throw new de.bebetter.backend.web.ApiException("Access denied.");
        return java.util.Map.of("token", tokens.createShortLived(user, 120));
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

    /** Zustimmungen nachholen (Abfrage nach dem Login, wenn loginResponse.consentRequired true war). */
    @PostMapping("/account/consents")
    public MessageResponse consents(@AuthenticationPrincipal Jwt jwt,
                                    @RequestBody(required = false) AccountRequests.Consents request) {
        var errors = RegistrationRules.checkConsents(request == null ? null : request.acceptTerms(),
                request == null ? null : request.healthConsent());
        if (!errors.isEmpty()) throw new InvalidInputException(errors);
        consents.recordRegistration(id(jwt), OffsetDateTime.now(clock));
        return new MessageResponse("Consent saved.");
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
