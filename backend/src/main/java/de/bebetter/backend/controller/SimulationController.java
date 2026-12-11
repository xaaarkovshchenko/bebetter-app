package de.bebetter.backend.controller;

import de.bebetter.backend.dto.PlanResponse;
import de.bebetter.backend.service.SimulationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SimulationController {

    private final SimulationService simulation;

    public SimulationController(SimulationService simulation) {
        this.simulation = simulation;
    }

    @PostMapping("/simulation/next-week")
    public PlanResponse.Simulation nextWeek(@AuthenticationPrincipal Jwt jwt) {
        return simulation.nextWeek(Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/simulation/reset")
    public PlanResponse.Simulation reset(@AuthenticationPrincipal Jwt jwt) {
        return simulation.reset(Long.valueOf(jwt.getSubject()));
    }
}
