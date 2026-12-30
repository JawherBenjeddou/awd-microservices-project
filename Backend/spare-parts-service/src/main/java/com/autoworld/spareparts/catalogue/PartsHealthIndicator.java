package com.autoworld.spareparts.catalogue;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class PartsHealthIndicator implements HealthIndicator {

    private final CatalogueService catalogue;

    public PartsHealthIndicator(CatalogueService catalogue) {
        this.catalogue = catalogue;
    }

    @Override
    public Health health() {
        try {
            long nombrePieces = catalogue.verifierCatalogue();
            return Health.up().withDetail("pieces", nombrePieces).build();
        } catch (ResponseStatusException ex) {
            return Health.down().withDetail("cause", ex.getReason()).withDetail("simulation", true).build();
        } catch (RuntimeException ex) {
            return Health.down().withDetail("cause", "Échec de la lecture du catalogue").build();
        }
    }
}
