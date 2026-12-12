package de.bebetter.nutrition;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

// Eigenständiger Ernährungsdienst (Port 8081, eigene Datenbank)
@SpringBootApplication
@ConfigurationPropertiesScan
public class NutritionApplication {

    public static void main(String[] args) {
        SpringApplication.run(NutritionApplication.class, args);
    }
}
