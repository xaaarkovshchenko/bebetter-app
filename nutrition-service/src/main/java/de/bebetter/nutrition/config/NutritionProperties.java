package de.bebetter.nutrition.config;

import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nutrition")
public record NutritionProperties(String backendUrl, String frontendUrl, String aiProvider,
                                  int plansPerDay, int photosPerDay, Integer aiRequestsPerDay,
                                  ZoneId zone) {

    /** Obergrenze aller KI-Anfragen (Pläne + Fotos) aller Nutzer zusammen je Tag; schützt das Free-Tier-Kontingent. */
    public NutritionProperties {
        if (aiRequestsPerDay == null) aiRequestsPerDay = 300;
    }
}
