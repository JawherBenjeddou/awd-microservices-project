package com.autoworld.vehiclerental.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.autoworld.vehiclerental.entity.StatutReservation;

public record ReservationResponse(Long id, Long vehiculeId, String clientId, LocalDate dateDebut,
		LocalDate dateFin, BigDecimal montantTotal, Long paiementId, StatutReservation statut,
		ContratResponse contrat, List<EtatDesLieuxResponse> etatsDesLieux) {
}
