package tn.esprit.autoworld.vehiclesales.client.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * A repair request as returned by MS3 (GET /api/repair-requests). Field names follow MS3's JSON.
 * status: SUBMITTED, QUOTED, ACCEPTED, IN_PROGRESS, COMPLETED, REJECTED, CANCELLED.
 * urgency: LOW, MEDIUM, HIGH.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DemandeReparationDto(UUID id, UUID customerId, UUID garageId, String problemDescription,
		String urgency, String status, BigDecimal quotedPrice, String currency, String garageComment,
		UUID garageServiceId, String garageServiceName, VehiculeReparationDto vehicle, Instant createdAt,
		Instant updatedAt) {

	/** Start of the description of the inspections MS1 books in MS3 (sync feature 3). */
	public static final String PREFIXE_INSPECTION = "Inspection avant achat";

	/** Not finished yet: the problem is still open. */
	private static final Set<String> OUVERTES = Set.of("SUBMITTED", "QUOTED", "ACCEPTED", "IN_PROGRESS");

	/** The car is with the garage right now (work accepted or started). */
	private static final Set<String> EN_ATELIER = Set.of("ACCEPTED", "IN_PROGRESS");

	/** Refused or cancelled requests say nothing about the car. */
	private static final Set<String> ANNULEES = Set.of("REJECTED", "CANCELLED");

	public boolean estOuverte() {
		return OUVERTES.contains(status);
	}

	public boolean estEnAtelier() {
		return EN_ATELIER.contains(status);
	}

	public boolean estAnnulee() {
		return ANNULEES.contains(status);
	}

	public boolean estTerminee() {
		return "COMPLETED".equals(status);
	}

	/** A pre-purchase inspection booked by MS1, not a repair: it says nothing bad about the car. */
	public boolean estInspectionAvantAchat() {
		return problemDescription != null && problemDescription.startsWith(PREFIXE_INSPECTION);
	}

	/** A real repair or maintenance job that is not cancelled. */
	public boolean estReparation() {
		return !estAnnulee() && !estInspectionAvantAchat();
	}
}
