package com.autoworld.repairmaintenance.integration.spareparts;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Contrat MS4 : liste des pieces compatibles avec un vehicule donne. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CompatiblePartsResponse(List<CompatiblePartDto> items) {

	public List<CompatiblePartDto> itemsOrEmpty() {
		return items == null ? List.of() : items;
	}
}
