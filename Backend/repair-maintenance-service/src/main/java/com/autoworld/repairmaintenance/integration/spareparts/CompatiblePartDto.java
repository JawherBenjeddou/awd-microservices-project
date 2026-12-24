package com.autoworld.repairmaintenance.integration.spareparts;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Contrat MS4 spare-parts-service : piece compatible avec un vehicule. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CompatiblePartDto(Long partId, String name, BigDecimal price, Integer stock) {
}
