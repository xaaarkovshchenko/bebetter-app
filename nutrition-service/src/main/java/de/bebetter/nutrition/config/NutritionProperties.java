package de.bebetter.nutrition.config;

import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nutrition")
public record NutritionProperties(String backendUrl, String frontendUrl, String aiProvider,
                                  int plansPerDay, int photosPerDay, ZoneId zone) {
}
