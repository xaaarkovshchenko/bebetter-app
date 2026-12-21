package de.bebetter.backend.config;

import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.service.AdminAccessService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Prüft bei jeder Adminseite, ob ein Sub-Admin die Berechtigung noch hat. Wird sie entzogen,
 * endet die laufende Admin-Session sofort (nicht erst beim Abmelden).
 */
@Component
public class AdminAccessInterceptor implements HandlerInterceptor {

    private final UserRepository users;
    private final AdminAccessService access;

    public AdminAccessInterceptor(UserRepository users, AdminAccessService access) {
        this.users = users;
        this.access = access;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        // Nur Admin-Sessions (SSO); die JSON-/GraphQL-Schnittstelle nutzt Tokens und bleibt dem Haupt-Admin
        if (!(auth instanceof UsernamePasswordAuthenticationToken) || !auth.isAuthenticated()
                || hasRole(auth, "ROLE_OWNER")
                || !hasRole(auth, "ROLE_ADMIN")) return true;
        boolean stillAllowed = users.findByEmailIgnoreCase(String.valueOf(auth.getName()))
                .map(u -> !u.isAdmin() && access.isSubAdmin(u.getId())).orElse(false);
        if (stillAllowed) return true;
        var session = req.getSession(false);
        if (session != null) session.invalidate();
        SecurityContextHolder.clearContext();
        res.sendError(403);
        return false;
    }

    private static boolean hasRole(Authentication auth, String role) {
        return auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
    }
}
