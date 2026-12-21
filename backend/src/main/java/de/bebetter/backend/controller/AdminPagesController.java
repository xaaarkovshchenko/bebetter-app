package de.bebetter.backend.controller;

import de.bebetter.backend.domain.User;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.security.TokenBlocklist;
import de.bebetter.backend.service.AccountService;
import de.bebetter.backend.dto.AccountRequests;
import de.bebetter.backend.service.AdminService;
import de.bebetter.backend.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import de.bebetter.backend.config.AdminLocaleResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
// KI-Log Nr. 18
/** Serverseitig gerenderter Adminbereich (MPA). */
@Controller
public class AdminPagesController {

    private final AdminService admin;
    private final UserRepository users;
    private final JwtDecoder decoder;
    private final TokenBlocklist blocklist;
    private final JdbcTemplate jdbc;
    private final AccountService accounts;
    private final String frontend;
    private final HttpSessionSecurityContextRepository sessions =
            new HttpSessionSecurityContextRepository();

    public AdminPagesController(AdminService admin, UserRepository users, JwtDecoder decoder,
                                TokenBlocklist blocklist, JdbcTemplate jdbc, AccountService accounts,
                                @Value("${FRONTEND_URL:http://localhost:5173}") String frontend) {
        this.admin = admin;
        this.users = users;
        this.decoder = decoder;
        this.blocklist = blocklist;
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.frontend = frontend.replaceAll("/+$", "");
    }

    /** Übergang aus dem React-Login: Token kommt einmal im POST-Body, nie in der URL. */
    @PostMapping("/admin/sso")
    public String sso(@RequestParam String token, HttpServletRequest req,
                      HttpServletResponse res) throws IOException {
        if (!frontend.equals(req.getHeader("Origin"))) {   // fester Origin
            res.sendError(403);
            return null;
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(token);
        } catch (JwtException ex) {
            return "redirect:" + frontend + "/login?adminError=1";
        }
        User user = users.findById(Long.valueOf(jwt.getSubject())).orElse(null);
        if (user == null || !user.isAdmin() || !"ADMIN".equals(jwt.getClaimAsString("role"))) {
            res.sendError(403);
            return null;
        }
        // Alte Session verwerfen, neue anlegen und SecurityContext ausdrücklich speichern
        var old = req.getSession(false);
        if (old != null) old.invalidate();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        SecurityContextHolder.setContext(context);
        sessions.saveContext(context, req, res);
        req.getSession().setAttribute("adminName", user.getName());
        rememberAppSettings(user.getId(), req);
        blocklist.block(jwt.getId(), jwt.getExpiresAt());   // Übergabe-Token verbrauchen (Aufruf wie in AuthService)
        return "redirect:/admin/overview";
    }

    @ModelAttribute("adminName")
    public String adminName(HttpServletRequest req) {
        var s = req.getSession(false);
        return s == null ? "Admin" : String.valueOf(s.getAttribute("adminName"));
    }

    /** Design der Adminseiten: dasselbe wie in der App (Konto-Einstellung), umschaltbar je Session. */
    @ModelAttribute("design")
    public String design(HttpServletRequest req) {
        var s = req.getSession(false);
        Object value = s == null ? null : s.getAttribute(DESIGN_KEY);
        return value instanceof String d && PAIRS.containsKey(d) ? d : DEFAULT_DESIGN;
    }

    /** Ziel des Hell/Dunkel-Knopfs: Lime Glass ↔ White Glass, Night Lime ↔ White Neon. */
    @ModelAttribute("otherDesign")
    public String otherDesign(HttpServletRequest req) {
        return PAIRS.get(design(req));
    }

    @ModelAttribute("darkDesign")
    public boolean darkDesign(HttpServletRequest req) {
        return DARK.contains(design(req));
    }

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest req) {
        return req.getRequestURI();
    }

    @PostMapping("/admin/settings/design")
    public String switchDesign(@RequestParam String design,
                               @RequestParam(defaultValue = "/admin/overview") String back,
                               HttpServletRequest req) {
        if (PAIRS.containsKey(design)) req.getSession().setAttribute(DESIGN_KEY, design);
        return "redirect:" + safeBack(back);
    }

    /** Einstellungsseite: Sprache und Design der Adminseiten. */
    @GetMapping("/admin/settings")
    public String settings(Model model, java.security.Principal principal) {
        model.addAttribute("designs", DESIGN_CHOICES);
        model.addAttribute("languages", LANGUAGE_CHOICES);
        return "admin/settings";
    }

    /** Speichert Sprache und Design im Konto (gilt dann auch in der App) und in der Session. */
    @PostMapping("/admin/settings")
    public String saveSettings(@RequestParam String design, @RequestParam String lang,
                               java.security.Principal principal, HttpServletRequest req,
                               RedirectAttributes flash) {
        if (!PAIRS.containsKey(design) || !AdminLocaleResolver.LANGUAGES.contains(lang))
            return "redirect:/admin/settings";
        var user = users.findByEmailIgnoreCase(principal.getName()).orElseThrow();
        accounts.updateSettings(user.getId(), new AccountRequests.Settings(design, lang));
        req.getSession().setAttribute(DESIGN_KEY, design);
        req.getSession().setAttribute(AdminLocaleResolver.SESSION_KEY, lang);
        flash.addFlashAttribute("success", "flash.settingsSaved");
        return "redirect:/admin/settings";
    }

    @GetMapping({"/admin", "/admin/"})
    public String start() {
        return "redirect:/admin/overview";
    }

    @GetMapping("/admin/overview")
    public String overview(Model model) {
        model.addAttribute("stats", admin.stats());
        model.addAttribute("latest", admin.userList().stream().limit(5).toList());
        return "admin/overview";
    }

    @GetMapping("/admin/accounts")
    public String accounts(Model model) {
        model.addAttribute("users", admin.userList());
        return "admin/accounts";
    }

    /** Berechtigung „Wochen simulieren“ ein- oder ausschalten (POST mit CSRF). */
    @PostMapping("/admin/accounts/{id}/simulation")
    public String simulation(@PathVariable Long id, @RequestParam boolean enabled,
                             RedirectAttributes flash) {
        try {
            admin.setSimulation(id, enabled);
            flash.addFlashAttribute("success", enabled ? "flash.simOn" : "flash.simOff");
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", errorKey(ex));
        }
        return "redirect:/admin/accounts";
    }

    /** GET zeigt nur die Sicherheitsabfrage – löscht nichts. */
    @GetMapping("/admin/accounts/{id}/delete")
    public String confirmDelete(@PathVariable Long id, Model model, RedirectAttributes flash) {
        try {
            model.addAttribute("user", admin.user(id));
            return "admin/account-delete";
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", "error.notFound");
            return "redirect:/admin/accounts";
        }
    }

    /** Erst das bestätigte POST-Formular (mit CSRF) löscht dauerhaft. */
    @PostMapping("/admin/accounts/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash) {
        try {
            admin.delete(id);
            flash.addFlashAttribute("success", "flash.deleted");
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", errorKey(ex));
        }
        return "redirect:/admin/accounts";
    }

    private static final String DESIGN_KEY = "adminDesign";
    private static final String DEFAULT_DESIGN = "liquid-glass";
    private static final Map<String, String> PAIRS = Map.of(
            "liquid-glass", "white-glass", "white-glass", "liquid-glass",
            "night-lime", "white-neon", "white-neon", "night-lime");
    private static final java.util.Set<String> DARK = java.util.Set.of("liquid-glass", "night-lime");
    /** Auswahl auf der Einstellungsseite: Anzeigename je Design bzw. Sprache. */
    record Choice(String id, String name) {}
    private static final List<Choice> DESIGN_CHOICES = List.of(
            new Choice("liquid-glass", "Lime Glass"), new Choice("white-glass", "White Glass"),
            new Choice("night-lime", "Night Lime"), new Choice("white-neon", "White Neon"));
    private static final List<Choice> LANGUAGE_CHOICES = List.of(
            new Choice("en", "English"), new Choice("de", "Deutsch"),
            new Choice("ru", "Русский"), new Choice("uk", "Українська"));
    /** Rücksprung nur auf eigene Adminseiten (kein offener Redirect). */
    private static final Pattern BACK = Pattern.compile("/admin/[a-z0-9/-]{0,80}");

    static String safeBack(String back) {
        return back != null && BACK.matcher(back).matches() && !back.contains("//")
                ? back : "/admin/overview";
    }

    /** Fehlertexte des Dienstes auf übersetzbare Schlüssel abbilden. */
    static String errorKey(ApiException ex) {
        return switch (String.valueOf(ex.getMessage())) {
            case "Admin cannot be deleted." -> "error.adminDelete";
            case "Admin cannot simulate weeks." -> "error.adminSimulate";
            default -> "error.notFound";
        };
    }

    /** Design und Sprache aus den App-Einstellungen des Admins übernehmen (falls gesetzt). */
    private void rememberAppSettings(Long userId, HttpServletRequest req) {
        var rows = jdbc.queryForList(
                "select design, sprache from nutzer_einstellung where nutzer_id = ?", userId);
        if (rows.isEmpty()) return;
        var session = req.getSession();
        if (rows.get(0).get("design") instanceof String d && PAIRS.containsKey(d))
            session.setAttribute(DESIGN_KEY, d);
        if (rows.get(0).get("sprache") instanceof String l && AdminLocaleResolver.LANGUAGES.contains(l))
            session.setAttribute(AdminLocaleResolver.SESSION_KEY, l);
    }
}
