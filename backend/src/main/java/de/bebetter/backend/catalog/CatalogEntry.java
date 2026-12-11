package de.bebetter.backend.catalog;

import de.bebetter.backend.domain.Goal;
import java.math.BigDecimal;
import java.util.Set;

/**
 * Eine Übung aus dem eigenen Katalog (Tabelle uebung).
 *
 * @param startFactor Anteil des wirksamen Körpergewichts für einen männlichen Anfänger
 *                    (bei PER_HAND pro Hantel, bei ASSISTED als Unterstützung); null bei Körpergewicht
 * @param steps       einstellbare Gewichte, aufsteigend; leer bei Körpergewicht
 */
public record CatalogEntry(String id, String name, String muscleGroup, Equipment equipment,
                           LoadType loadType, WeightSteps steps, BigDecimal startFactor,
                           boolean advancedOnly, Set<Goal> goals,
                           String easierId, String harderId) {

    public boolean bodyweight() {
        return loadType == LoadType.BODYWEIGHT;
    }
}
