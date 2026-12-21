package de.bebetter.backend.controller;

import de.bebetter.backend.domain.User;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.security.TokenBlocklist;
import de.bebetter.backend.service.AccountService;
import de.bebetter.backend.dto.AccountRequests;
import de.bebetter.backend.service.AdminAccessService;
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
    private final AdminAccessService access;
    private final de.bebetter.backend.service.SystemStatusService systemStatus;
    private final de.bebetter.backend.service.AdminCatalogService catalogAdmin;
    private final de.bebetter.backend.service.SupportService support;
    private final de.bebetter.backend.service.AdminTwoFactorService twoFactor;
    private final de.bebetter.backend.service.DashboardService dashboard;
    private final de.bebetter.backend.service.NutritionAdminClient nutritionStats;
    private final String frontend;
    private final HttpSessionSecurityContextRepository sessions =
            new HttpSessionSecurityContextRepository();

    public AdminPagesController(AdminService admin, UserRepository users, JwtDecoder decoder,
                                TokenBlocklist blocklist, JdbcTemplate jdbc, AccountService accounts, AdminAccessService access,
                                de.bebetter.backend.service.DashboardService dashboard,
                                de.bebetter.backend.service.SystemStatusService systemStatus,
                                de.bebetter.backend.service.AdminCatalogService catalogAdmin,
                                de.bebetter.backend.service.SupportService support,
                                de.bebetter.backend.service.AdminTwoFactorService twoFactor,
                                de.bebetter.backend.service.NutritionAdminClient nutritionStats,
                                @Value("${FRONTEND_URL:http://localhost:5173}") String frontend) {
        this.admin = admin;
        this.users = users;
        this.decoder = decoder;
        this.blocklist = blocklist;
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.access = access;
        this.dashboard = dashboard;
        this.systemStatus = systemStatus;
        this.catalogAdmin = catalogAdmin;
        this.support = support;
        this.twoFactor = twoFactor;
        this.nutritionStats = nutritionStats;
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
        String role = jwt.getClaimAsString("role");
        // Haupt-Admin: Rolle ADMIN. Sub-Admin: normales Konto (USER) mit Eintrag in admin_berechtigung.
        boolean owner = user != null && user.isAdmin() && "ADMIN".equals(role);
        boolean sub = user != null && !user.isAdmin() && "USER".equals(role) && access.isSubAdmin(user.getId());
        if (!owner && !sub) {
            res.sendError(403);
            return null;
        }
        blocklist.block(jwt.getId(), jwt.getExpiresAt());   // Übergabe-Token verbrauchen (Aufruf wie in AuthService)
        if (twoFactor.enabled()) {
            // Erst Passwort bzw. App-Konto (Token), dann der zweite Faktor: bis dahin gibt es keine Admin-Rechte
            var old = req.getSession(false);
            if (old != null) old.invalidate();
            var pending = req.getSession(true);
            pending.setAttribute(P_ID, user.getId());
            pending.setAttribute(P_OWNER, owner);
            pending.setAttribute(P_AT, System.currentTimeMillis());
            rememberAppSettings(user.getId(), req);
            return "redirect:/admin/2fa";
        }
        finishLogin(user, owner, req, res);
        return "redirect:/admin/overview";
    }

    /** Erst jetzt entsteht die Admin-Session (alte Session verwerfen, SecurityContext ausdrücklich speichern). */
    private void finishLogin(User user, boolean owner, HttpServletRequest req, HttpServletResponse res) {
        var old = req.getSession(false);
        if (old != null) old.invalidate();
        var context = SecurityContextHolder.createEmptyContext();
        var authorities = owner
                ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_OWNER"))
                : List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user.getEmail(), null, authorities));
        SecurityContextHolder.setContext(context);
        sessions.saveContext(context, req, res);
        req.getSession().setAttribute("adminName", user.getName());
        rememberAppSettings(user.getId(), req);
        access.log(user, AdminAccessService.LOGIN, null);
    }

    // ---------- Zwei-Faktor ----------

    private static final String P_ID = "twofaUser";
    private static final String P_OWNER = "twofaOwner";
    private static final String P_AT = "twofaAt";
    private static final String P_SECRET = "twofaSecret";
    private static final long PENDING_MILLIS = 10 * 60 * 1000L;

    /** Das Konto, das gerade zwischen Token/Passwort und Code steht; null, wenn nichts offen oder abgelaufen. */
    private User pending(HttpServletRequest req) {
        var session = req.getSession(false);
        if (session == null || !(session.getAttribute(P_ID) instanceof Long id)
                || !(session.getAttribute(P_AT) instanceof Long at)
                || System.currentTimeMillis() - at > PENDING_MILLIS) {
            if (session != null) session.invalidate();
            return null;
        }
        return users.findById(id).orElse(null);
    }

    private static boolean signedIn() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    @GetMapping("/admin/2fa")
    public String twoFactorPage(HttpServletRequest req, Model model) {
        if (signedIn()) return "redirect:/admin/overview";
        User user = pending(req);
        if (user == null) return "redirect:" + frontend + "/login";
        boolean setup = !twoFactor.enrolled(user.getId());
        model.addAttribute("setup", setup);
        if (setup) {
            var session = req.getSession();
            String secret = session.getAttribute(P_SECRET) instanceof String known ? known : null;
            if (secret == null) {
                secret = twoFactor.newSecret();
                session.setAttribute(P_SECRET, secret);
            }
            String spaced = secret.replaceAll("(.{4})", "$1 ").trim();
            model.addAttribute("secret", spaced);
            model.addAttribute("qr", twoFactor.qr(twoFactor.uri(user.getEmail(), secret)));
        }
        return "admin/two-factor";
    }

    @PostMapping("/admin/2fa")
    public String twoFactorSubmit(@RequestParam String code, HttpServletRequest req,
                                  HttpServletResponse res, RedirectAttributes flash) {
        User user = pending(req);
        if (user == null) return "redirect:" + frontend + "/login";
        boolean owner = Boolean.TRUE.equals(req.getSession().getAttribute(P_OWNER));
        boolean setup = !twoFactor.enrolled(user.getId());
        try {
            if (setup) {
                String secret = req.getSession().getAttribute(P_SECRET) instanceof String known ? known : null;
                if (secret == null) return "redirect:/admin/2fa";
                List<String> codes = twoFactor.confirm(user.getId(), secret, code);
                if (codes == null) {
                    flash.addFlashAttribute("error", "error.twofaWrong");
                    return "redirect:/admin/2fa";
                }
                finishLogin(user, owner, req, res);
                access.log(user, AdminAccessService.TWOFA_ENABLED, null);
                flash.addFlashAttribute("recoveryCodes", codes);
                return "redirect:/admin/2fa/codes";
            }
            if (!twoFactor.verify(user.getId(), code)) {
                flash.addFlashAttribute("error", "error.twofaWrong");
                return "redirect:/admin/2fa";
            }
        } catch (de.bebetter.backend.web.TooManyRequestsException ex) {
            flash.addFlashAttribute("error", "error.twofaLocked");
            return "redirect:/admin/2fa";
        }
        finishLogin(user, owner, req, res);
        return "redirect:/admin/overview";
    }

    /** Wiederherstellungscodes: nur direkt nach der Einrichtung sichtbar (Flash), danach nie wieder. */
    @GetMapping("/admin/2fa/codes")
    public String twoFactorCodes(Model model) {
        if (!model.containsAttribute("recoveryCodes")) return "redirect:/admin/overview";
        return "admin/two-factor-codes";
    }

    @PostMapping("/admin/admins/{id}/2fa-reset")
    public String resetTwoFactor(@PathVariable Long id, java.security.Principal principal, RedirectAttributes flash) {
        if (!access.isSubAdmin(id)) {
            flash.addFlashAttribute("error", "error.notSub");
        } else {
            twoFactor.reset(id);
            access.log(actor(principal), AdminAccessService.TWOFA_RESET, id);
            flash.addFlashAttribute("success", "flash.twofaReset");
        }
        return "redirect:/admin/admins";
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

    /** Nur der Haupt-Admin sieht „Sub-Admins“ und darf Sub-Admins löschen. */
    @ModelAttribute("owner")
    public boolean owner(HttpServletRequest req) {
        return req.isUserInRole("OWNER");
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

    /** Sub-Admins verwalten (nur Haupt-Admin; in SecurityConfig auf ROLE_OWNER beschränkt). */
    @GetMapping("/admin/admins")
    public String admins(Model model) {
        model.addAttribute("subAdmins", access.subAdmins());
        model.addAttribute("twoFactorOn", twoFactor.enrolledIds());
        return "admin/admins";
    }

    @PostMapping("/admin/admins")
    public String addSubAdmin(@RequestParam String email, java.security.Principal principal,
                              RedirectAttributes flash) {
        try {
            access.add(actor(principal), email);
            flash.addFlashAttribute("success", "flash.subAdded");
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", errorKey(ex));
        }
        return "redirect:/admin/admins";
    }

    @PostMapping("/admin/admins/{id}/remove")
    public String removeSubAdmin(@PathVariable Long id, java.security.Principal principal,
                                 RedirectAttributes flash) {
        try {
            access.remove(actor(principal), id);
            twoFactor.reset(id);
            flash.addFlashAttribute("success", "flash.subRemoved");
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", errorKey(ex));
        }
        return "redirect:/admin/admins";
    }

    // ---------- Support ----------

    @GetMapping("/admin/support")
    public String supportList(@RequestParam(required = false) String state, Model model) {
        String s = "done".equals(state) || "all".equals(state) ? state : "open";
        model.addAttribute("tickets", support.list(s));
        model.addAttribute("state", s);
        return "admin/support";
    }

    @PostMapping("/admin/support/{id}/done")
    public String supportDone(@PathVariable long id, @RequestParam boolean done,
                              @RequestParam(defaultValue = "open") String state,
                              java.security.Principal principal, RedirectAttributes flash) {
        try {
            support.setDone(actor(principal), id, done);
            flash.addFlashAttribute("success", done ? "flash.supportDone" : "flash.supportReopened");
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", errorKey(ex));
        }
        return "redirect:/admin/support?state=" + ("done".equals(state) || "all".equals(state) ? state : "open");
    }

    // ---------- Übungskatalog ----------

    @GetMapping("/admin/catalog")
    public String catalogList(@RequestParam(required = false) String q, @RequestParam(required = false) String group,
                              @RequestParam(required = false) String equipment,
                              @RequestParam(required = false) String state, Model model) {
        model.addAttribute("rows", catalogAdmin.list(q, group, equipment, state));
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("fGroup", group == null ? "" : group);
        model.addAttribute("fEquipment", equipment == null ? "" : equipment);
        model.addAttribute("fState", state == null ? "" : state);
        catalogLists(model);
        return "admin/catalog";
    }

    @GetMapping("/admin/catalog/new")
    public String catalogNew(Model model) {
        model.addAttribute("isNew", true);
        model.addAttribute("f", new CatalogFormView("", "quads", "DUMBBELL", "TOTAL", "0.150", false,
                List.of("MUSCLE_GAIN", "FAT_LOSS", "HEALTH"), ""));
        catalogLists(model);
        return "admin/catalog-form";
    }

    @GetMapping("/admin/catalog/{id}")
    public String catalogEdit(@PathVariable String id, Model model, RedirectAttributes flash) {
        try {
            var d = catalogAdmin.detail(id);
            model.addAttribute("isNew", false);
            model.addAttribute("d", d);
            model.addAttribute("f", new CatalogFormView(d.row().name(), d.row().group(), d.row().equipment(),
                    d.row().loadType(), d.startFactor() == null ? "" : d.startFactor().toPlainString(),
                    d.row().advancedOnly(), d.goals(), d.mediaSearch() == null ? "" : d.mediaSearch()));
            catalogLists(model);
            return "admin/catalog-form";
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", errorKey(ex));
            return "redirect:/admin/catalog";
        }
    }

    @PostMapping("/admin/catalog")
    public String catalogCreate(@ModelAttribute CatalogFormView f, java.security.Principal principal, Model model,
                                RedirectAttributes flash) {
        try {
            String id = catalogAdmin.create(actor(principal), f.toForm());
            flash.addFlashAttribute("success", "flash.catalogCreated");
            return "redirect:/admin/catalog/" + id;
        } catch (ApiException ex) {
            model.addAttribute("isNew", true);
            model.addAttribute("f", f);
            model.addAttribute("error", errorKey(ex));
            catalogLists(model);
            return "admin/catalog-form";
        }
    }

    @PostMapping("/admin/catalog/{id}")
    public String catalogUpdate(@PathVariable String id, @ModelAttribute CatalogFormView f,
                                java.security.Principal principal, Model model, RedirectAttributes flash) {
        try {
            catalogAdmin.update(actor(principal), id, f.toForm());
            flash.addFlashAttribute("success", "flash.catalogSaved");
            return "redirect:/admin/catalog/" + id;
        } catch (ApiException ex) {
            model.addAttribute("isNew", false);
            try {
                model.addAttribute("d", catalogAdmin.detail(id));
            } catch (ApiException gone) {
                flash.addFlashAttribute("error", errorKey(gone));
                return "redirect:/admin/catalog";
            }
            model.addAttribute("f", f);
            model.addAttribute("error", errorKey(ex));
            catalogLists(model);
            return "admin/catalog-form";
        }
    }

    @PostMapping("/admin/catalog/{id}/active")
    public String catalogActive(@PathVariable String id, @RequestParam boolean active,
                                java.security.Principal principal, RedirectAttributes flash) {
        try {
            catalogAdmin.setActive(actor(principal), id, active);
            flash.addFlashAttribute("success", active ? "flash.catalogShown" : "flash.catalogHidden");
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", errorKey(ex));
        }
        return "redirect:/admin/catalog/" + id;
    }

    private void catalogLists(Model model) {
        model.addAttribute("groups", de.bebetter.backend.service.AdminCatalogService.GROUPS);
        model.addAttribute("equipments", de.bebetter.backend.service.AdminCatalogService.EQUIPMENT);
        model.addAttribute("loadTypes", de.bebetter.backend.service.AdminCatalogService.LOAD_TYPES);
        model.addAttribute("goalCodes", de.bebetter.backend.service.AdminCatalogService.GOALS);
    }

    /** Formularwerte der Übungsseite (Text, damit auch falsche Eingaben wieder angezeigt werden können). */
    public static class CatalogFormView {
        public String name, group, equipment, loadType, startFactor, mediaSearch;
        public boolean advancedOnly;
        public List<String> goals = List.of();

        public CatalogFormView() {}

        CatalogFormView(String name, String group, String equipment, String loadType, String startFactor,
                        boolean advancedOnly, List<String> goals, String mediaSearch) {
            this.name = name; this.group = group; this.equipment = equipment; this.loadType = loadType;
            this.startFactor = startFactor; this.advancedOnly = advancedOnly; this.goals = goals;
            this.mediaSearch = mediaSearch;
        }

        public String getName() { return name; }
        public void setName(String v) { name = v; }
        public String getGroup() { return group; }
        public void setGroup(String v) { group = v; }
        public String getEquipment() { return equipment; }
        public void setEquipment(String v) { equipment = v; }
        public String getLoadType() { return loadType; }
        public void setLoadType(String v) { loadType = v; }
        public String getStartFactor() { return startFactor; }
        public void setStartFactor(String v) { startFactor = v; }
        public String getMediaSearch() { return mediaSearch; }
        public void setMediaSearch(String v) { mediaSearch = v; }
        public boolean isAdvancedOnly() { return advancedOnly; }
        public void setAdvancedOnly(boolean v) { advancedOnly = v; }
        public List<String> getGoals() { return goals; }
        public void setGoals(List<String> v) { goals = v == null ? List.of() : v; }

        de.bebetter.backend.service.AdminCatalogService.Form toForm() {
            java.math.BigDecimal factor = null;
            try {
                if (startFactor != null && !startFactor.isBlank())
                    factor = new java.math.BigDecimal(startFactor.trim().replace(',', '.'));
            } catch (NumberFormatException ex) {
                throw new ApiException("error.catalogFactor");
            }
            return new de.bebetter.backend.service.AdminCatalogService.Form(name, group, equipment, loadType,
                    factor, advancedOnly, goals, mediaSearch);
        }
    }

    /** Systemstatus: Datenbank, Ernährungsdienst, KI, Version. Nur Lesen. */
    @GetMapping("/admin/status")
    public String status(Model model) {
        var st = systemStatus.status();
        model.addAttribute("st", st);
        model.addAttribute("uptime", st.uptime().toDays() + " d " + st.uptime().toHoursPart() + " h "
                + st.uptime().toMinutesPart() + " min");
        return "admin/status";
    }

    /** Aktionsprotokoll (alle Admins, nur lesen). */
    @GetMapping("/admin/log")
    public String log(Model model) {
        model.addAttribute("entries", access.recent(200));
        return "admin/log";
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
        var board = dashboard.dashboard();
        model.addAttribute("board", board);
        model.addAttribute("openSupport", support.openCount());
        var food = nutritionStats.stats();
        model.addAttribute("food", food.orElse(null));
        model.addAttribute("foodMax", food.map(f -> Math.max(1, Math.max(f.aiLimit() / 10,
                f.aiPerDay().stream().mapToInt(de.bebetter.backend.service.NutritionAdminClient.DayCount::count).max().orElse(1)))).orElse(1));
        model.addAttribute("latest", admin.userList().stream().limit(5).toList());
        return "admin/overview";
    }

    /** Nutzerliste; sortierbar nach Name, E-Mail, Datum, Rolle (sort/dir als Query-Parameter). */
    @GetMapping("/admin/accounts")
    public String accounts(@RequestParam(defaultValue = "date") String sort,
                           @RequestParam(defaultValue = "desc") String dir, Model model) {
        var list = new java.util.ArrayList<>(admin.userList());
        java.util.Comparator<de.bebetter.backend.dto.AdminUserDto> by = switch (sort) {
            case "name" -> java.util.Comparator.comparing(u -> u.name().toLowerCase(java.util.Locale.ROOT));
            case "email" -> java.util.Comparator.comparing(u -> u.email().toLowerCase(java.util.Locale.ROOT));
            case "role" -> java.util.Comparator.comparing(de.bebetter.backend.dto.AdminUserDto::role);
            default -> java.util.Comparator.comparing(de.bebetter.backend.dto.AdminUserDto::registeredAt);
        };
        boolean desc = !"asc".equals(dir);
        list.sort(desc ? by.reversed() : by);
        model.addAttribute("users", list);
        model.addAttribute("sort", List.of("name", "email", "role").contains(sort) ? sort : "date");
        model.addAttribute("dir", desc ? "desc" : "asc");
        model.addAttribute("subAdminIds", access.subAdminIds());
        return "admin/accounts";
    }

    /** Detailseite eines Kontos mit Kennzahlen und den Aktionen Sperren, Abmelden, Löschen. */
    @GetMapping("/admin/accounts/{id}")
    public String accountDetail(@PathVariable Long id, Model model, RedirectAttributes flash) {
        try {
            model.addAttribute("detail", admin.details(id));
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", "error.notFound");
            return "redirect:/admin/accounts";
        }
        model.addAttribute("subAdmin", access.isSubAdmin(id));
        return "admin/account-detail";
    }

    @PostMapping("/admin/accounts/{id}/suspend")
    public String suspend(@PathVariable Long id, @RequestParam boolean enabled,
                          java.security.Principal principal, HttpServletRequest req, RedirectAttributes flash) {
        return managed(id, req, flash, "/admin/accounts/" + id, () -> {
            User actor = actor(principal);
            admin.setSuspended(id, enabled);
            access.log(actor, enabled ? AdminAccessService.USER_SUSPENDED
                    : AdminAccessService.USER_UNSUSPENDED, id);
            return enabled ? "flash.suspended" : "flash.unsuspended";
        });
    }

    @PostMapping("/admin/accounts/{id}/logout-all")
    public String logoutAll(@PathVariable Long id, java.security.Principal principal,
                            HttpServletRequest req, RedirectAttributes flash) {
        return managed(id, req, flash, "/admin/accounts/" + id, () -> {
            User actor = actor(principal);
            admin.logoutEverywhere(id);
            access.log(actor, AdminAccessService.USER_LOGOUT_ALL, id);
            return "flash.loggedOutAll";
        });
    }

    /** Berechtigung „Wochen simulieren“ ein- oder ausschalten (POST mit CSRF). */
    @PostMapping("/admin/accounts/{id}/simulation")
    public String simulation(@PathVariable Long id, @RequestParam boolean enabled,
                             java.security.Principal principal, RedirectAttributes flash) {
        try {
            admin.setSimulation(id, enabled);
            access.log(actor(principal), enabled ? AdminAccessService.SIMULATION_ON
                    : AdminAccessService.SIMULATION_OFF, id);
            flash.addFlashAttribute("success", enabled ? "flash.simOn" : "flash.simOff");
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", errorKey(ex));
        }
        return "redirect:/admin/accounts";
    }

    /** GET zeigt nur die Sicherheitsabfrage – löscht nichts. */
    @GetMapping("/admin/accounts/{id}/delete")
    public String confirmDelete(@PathVariable Long id, Model model, HttpServletRequest req,
                                RedirectAttributes flash) {
        if (access.isSubAdmin(id) && !req.isUserInRole("OWNER")) {
            flash.addFlashAttribute("error", "error.ownerOnly");
            return "redirect:/admin/accounts";
        }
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
    public String delete(@PathVariable Long id, java.security.Principal principal,
                         HttpServletRequest req, RedirectAttributes flash) {
        if (access.isSubAdmin(id) && !req.isUserInRole("OWNER")) {
            flash.addFlashAttribute("error", "error.ownerOnly");
            return "redirect:/admin/accounts";
        }
        try {
            User actor = actor(principal);
            admin.delete(id);
            access.log(actor, AdminAccessService.USER_DELETED, id);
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
            case "error.noAccount", "error.isAdmin", "error.alreadySub", "error.notSub",
                 "error.adminSuspend", "error.adminLogout", "error.catalogNotFound", "error.catalogName",
                 "error.catalogExists", "error.catalogField", "error.catalogCombo", "error.catalogFactor",
                 "error.catalogGoals", "error.catalogChain", "error.supportNotFound" -> ex.getMessage();
            default -> "error.notFound";
        };
    }

    /** Aktion auf ein Konto: Sub-Admins als Ziel nur durch den Haupt-Admin; Fehler werden als Hinweis gezeigt. */
    private String managed(Long id, HttpServletRequest req, RedirectAttributes flash, String back,
                           java.util.function.Supplier<String> action) {
        if (access.isSubAdmin(id) && !req.isUserInRole("OWNER")) {
            flash.addFlashAttribute("error", "error.ownerOnly");
            return "redirect:" + back;
        }
        try {
            flash.addFlashAttribute("success", action.get());
        } catch (ApiException ex) {
            flash.addFlashAttribute("error", errorKey(ex));
        }
        return "redirect:" + back;
    }

    private User actor(java.security.Principal principal) {
        return users.findByEmailIgnoreCase(principal.getName()).orElseThrow();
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
