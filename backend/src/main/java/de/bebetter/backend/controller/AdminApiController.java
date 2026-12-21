package de.bebetter.backend.controller;

import de.bebetter.backend.dto.AdminUserDto;
import de.bebetter.backend.dto.StatsResponse;
import de.bebetter.backend.dto.UserDeletedResponse;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.service.AdminAccessService;
import de.bebetter.backend.service.AdminService;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;
// KI-Log Nr. 18
/** JSON-API für Admins – verlangt ein ADMIN-Bearer-Token (/admin/** in SecurityConfig). */
@RestController
public class AdminApiController {

    private final AdminService admin;
    private final AdminAccessService access;
    private final UserRepository users;

    public AdminApiController(AdminService admin, AdminAccessService access, UserRepository users) {
        this.admin = admin;
        this.access = access;
        this.users = users;
    }

    @GetMapping("/admin/users")
    public List<AdminUserDto> users() { return admin.userList(); }

    @GetMapping("/admin/stats")
    public StatsResponse stats() { return admin.stats(); }

    @DeleteMapping("/admin/users/{id}")
    public UserDeletedResponse delete(@PathVariable Long id, Authentication auth) {
        var actor = users.findById(Long.valueOf(auth.getName())).orElseThrow();
        var result = admin.delete(id);
        access.log(actor, AdminAccessService.USER_DELETED, id);
        return result;
    }
}