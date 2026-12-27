package com.autoworld.repairmaintenance.integration.spareparts;

import java.util.List;

/** Contrat MS4 : demande de verification de stock pour une liste de pieces. */
public record PartAvailabilityRequest(List<Item> items) {

	public record Item(Long partId, Integer quantity) {
	}
}
