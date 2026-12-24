package tn.esprit.autoworld.vehiclesales.client.dto;

import java.util.UUID;

/** Body of POST /api/repair-requests on MS3. Field names follow MS3's JSON. */
public record NouvelleDemandeReparationDto(UUID customerId, UUID garageId, Long vehicleListingId, String problemDescription,
		String urgency, UUID garageServiceId, VehiculeReparationDto vehicle) {

	/**
	 * MS3 identifies customers with a UUID, MS1 with the numeric profile id. The id is carried in
	 * the low bits, so user 7 becomes 00000000-0000-0000-0000-000000000007 and stays readable.
	 */
	public static UUID uuidUtilisateur(Long id) {
		return new UUID(0L, id);
	}
}
