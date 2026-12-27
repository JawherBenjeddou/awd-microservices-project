package com.autoworld.vehiclerental.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ReservationRequest(
		@NotNull @Positive Long vehiculeId,
		/** Ignore quand l'appelant est authentifie : le client est le profil du jeton (profile_id). */
		String clientId,
		@NotNull LocalDate dateDebut,
		@NotNull LocalDate dateFin) {
}
