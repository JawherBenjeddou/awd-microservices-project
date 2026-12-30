package com.autoworld.spareparts.catalogue;

import io.swagger.v3.oas.annotations.Hidden;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@Profile("demo")
@RestController
public class CatalogueDemoController {

    private final CatalogueService catalogue;

    public CatalogueDemoController(CatalogueService catalogue) {
        this.catalogue = catalogue;
    }

    @PutMapping("/demo/catalogue/availability")
    public Map<String, Boolean> disponibilite(@RequestParam boolean disponible) {
        catalogue.setDisponible(disponible);
        return Map.of("simulation", true, "catalogueDisponible", disponible);
    }
}
