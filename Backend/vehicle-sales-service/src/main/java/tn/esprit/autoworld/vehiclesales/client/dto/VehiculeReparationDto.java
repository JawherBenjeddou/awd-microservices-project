package tn.esprit.autoworld.vehiclesales.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** The vehicle part of an MS3 repair request. Field names follow MS3's JSON. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VehiculeReparationDto(String vehicleBrand, String vehicleModel, Integer vehicleYear,
		String licensePlate, Integer mileageKm) {
}
