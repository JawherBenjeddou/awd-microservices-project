package com.autoworld.professional.service;

import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.autoworld.professional.client.RentalClient;
import com.autoworld.professional.client.VehiculeLocationDto;
import com.autoworld.professional.exception.ServiceUnavailableException;

import feign.FeignException;

/** Communication synchrone MS5 -> MS2 : flotte d'une agence. */
@Service
public class FlotteService {

	private static final Logger LOGGER = LoggerFactory.getLogger(FlotteService.class);

	private final RentalClient rentalClient;

	public FlotteService(RentalClient rentalClient) {
		this.rentalClient = rentalClient;
	}

	public List<VehiculeLocationDto> flotte(Long agenceId, Boolean actif) {
		try {
			List<VehiculeLocationDto> vehicules = rentalClient.vehicules(actif).stream()
					.filter(v -> Objects.equals(v.agenceId(), agenceId))
					.toList();
			LOGGER.info("[SYNC] MS2 a retourne {} vehicule(s) pour l'agence {}", vehicules.size(), agenceId);
			return vehicules;
		}
		catch (FeignException exception) {
			throw new ServiceUnavailableException("MS2 (location) est indisponible", exception);
		}
	}
}
