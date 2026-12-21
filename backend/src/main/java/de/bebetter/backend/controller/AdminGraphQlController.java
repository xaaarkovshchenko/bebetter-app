package de.bebetter.backend.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import de.bebetter.backend.dto.AdminUserDto;
import de.bebetter.backend.dto.StatsResponse;
import de.bebetter.backend.dto.UserDeletedResponse;
import de.bebetter.backend.repository.UserRepository;
import de.bebetter.backend.service.AdminAccessService;
import de.bebetter.backend.service.AdminService;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
// KI-Log Nr. 18,28
/** GraphQL-Variante der Admin-Daten – dieselbe Logik wie Adminseiten und Admin-JSON. */
@Controller
@PreAuthorize("hasRole('ADMIN')")
public class AdminGraphQlController {

    private final AdminService admin;
    private final AdminAccessService access;
    private final UserRepository users;

    public AdminGraphQlController(AdminService admin, AdminAccessService access, UserRepository users) {
        this.admin = admin;
        this.access = access;
        this.users = users;
    }

    @QueryMapping
    public List<AdminUserDto> adminUsers() {
        return admin.userList();
    }

    @QueryMapping
    public StatsResponse adminStats() {
        return admin.stats();
    }

    @MutationMapping
    public UserDeletedResponse deleteUser(@Argument Long id, Authentication auth) {
        var actor = users.findById(Long.valueOf(auth.getName())).orElseThrow();
        var result = admin.delete(id);
        access.log(actor, AdminAccessService.USER_DELETED, id);
        return result;
    }
}