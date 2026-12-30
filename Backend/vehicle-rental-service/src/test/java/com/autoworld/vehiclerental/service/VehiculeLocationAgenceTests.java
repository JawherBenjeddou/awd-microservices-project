package com.autoworld.vehiclerental.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.autoworld.vehiclerental.client.ProfessionalProfileResponse;
import com.autoworld.vehiclerental.client.ProfilesClient;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.exception.ResourceNotFoundException;
import com.autoworld.vehiclerental.exception.ServiceUnavailableException;
import com.autoworld.vehiclerental.repository.IndisponibiliteRepository;
import com.autoworld.vehiclerental.repository.ReservationRepository;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;

/** Logique de GET /api/rentals/vehicles/{id}/agency (le client MS5 est simule ici, l'appel reel est teste ailleurs). */
class VehiculeLocationAgenceTests {

	private VehiculeLocationRepository vehiculeRepository;
	private ProfilesClient profilesClient;
	private VehiculeLocationService service;

	@BeforeEach
	void setUp() {
		vehiculeRepository = mock(VehiculeLocationRepository.class);
		profilesClient = mock(ProfilesClient.class);
		service = new VehiculeLocationService(vehiculeRepository, profilesClient,
				mock(VerificationAgenceService.class), mock(IndisponibiliteRepository.class),
				mock(ReservationRepository.class));
	}

	@Test
	void callsMs5WithTheAgencyIdStoredOnTheVehicleNotTheVehicleId() {
		VehiculeLocation vehicule = new VehiculeLocation();
		vehicule.setAgenceId(42L);
		ProfessionalProfileResponse attendu = new ProfessionalProfileResponse(42L, "Agence Test", "Tunis", true);
		when(vehiculeRepository.findById(7L)).thenReturn(Optional.of(vehicule));
		when(profilesClient.profil(42L)).thenReturn(attendu);

		assertEquals(attendu, service.obtenirAgence(7L));
		verify(profilesClient).profil(42L);
	}

	@Test
	void unknownVehicleIsNotFoundAndMs5IsNeverCalled() {
		when(vehiculeRepository.findById(99L)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> service.obtenirAgence(99L));
		verifyNoInteractions(profilesClient);
	}

	@Test
	void ms5FailuresArePropagated() {
		VehiculeLocation vehicule = new VehiculeLocation();
		vehicule.setAgenceId(42L);
		when(vehiculeRepository.findById(7L)).thenReturn(Optional.of(vehicule));
		when(profilesClient.profil(42L)).thenThrow(new ServiceUnavailableException("MS5 indisponible"));

		assertThrows(ServiceUnavailableException.class, () -> service.obtenirAgence(7L));
	}

	@Test
	void emptyMs5ResponseIsReportedAsUnavailable() {
		VehiculeLocation vehicule = new VehiculeLocation();
		vehicule.setAgenceId(42L);
		when(vehiculeRepository.findById(7L)).thenReturn(Optional.of(vehicule));
		when(profilesClient.profil(42L)).thenReturn(null);

		assertThrows(ServiceUnavailableException.class, () -> service.obtenirAgence(7L));
	}
}
