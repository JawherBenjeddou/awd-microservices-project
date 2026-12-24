package tn.esprit.autoworld.vehiclesales.client.dto;

/**
 * Remote DTO: a user profile as returned by MS5 for GET /api/profiles/{id}.
 * The component names are the JSON keys sent by MS5.
 */
public record ProfileDto(Long id, String firstName, String lastName, String email, String phone, String city) {
}
