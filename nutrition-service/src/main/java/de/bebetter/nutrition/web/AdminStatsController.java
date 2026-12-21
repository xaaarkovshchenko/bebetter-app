package de.bebetter.nutrition.web;

import de.bebetter.nutrition.service.NutritionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Interne Schnittstelle für das Admin-Dashboard des Haupt-Backends (Schlüssel im Header, siehe AdminKeyFilter). */
@RestController
@RequestMapping("/nutrition/internal")
public class AdminStatsController {

    private final NutritionService service;

    public AdminStatsController(NutritionService service) {
        this.service = service;
    }

    @GetMapping("/admin-stats")
    public NutritionService.AdminStats stats() {
        return service.adminStats();
    }
}
