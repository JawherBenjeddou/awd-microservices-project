package com.autoworld.vehiclerental.dto;

import java.util.List;

import com.autoworld.vehiclerental.client.PaymentStatusResponse;
import com.autoworld.vehiclerental.client.ProfessionalProfileResponse;

/**
 * Dossier complet d'une location : donnees de MS2, agence lue dans MS5 et paiement lu dans MS6.
 * Un service distant injoignable laisse son champ a null et ajoute un avertissement.
 */
public record DossierLocationResponse(ReservationResponse reservation, VehiculeResponse vehicule,
		ProfessionalProfileResponse agence, PaymentStatusResponse paiement, ProchaineEtape prochaineEtape,
		List<String> avertissements) {
}
