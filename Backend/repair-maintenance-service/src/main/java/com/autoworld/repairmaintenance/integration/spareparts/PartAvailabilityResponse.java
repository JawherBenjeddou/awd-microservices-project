package com.autoworld.repairmaintenance.integration.spareparts;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Contrat MS4 : stock et prix des pieces demandees. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PartAvailabilityResponse(boolean allAvailable, BigDecimal total, List<Line> lines) {

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Line(Long partId, String name, BigDecimal unitPrice, Integer quantity, Integer stock,
			BigDecimal lineTotal, boolean available) {
	}
}
