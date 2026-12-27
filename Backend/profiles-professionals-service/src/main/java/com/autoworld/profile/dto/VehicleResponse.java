package com.autoworld.profile.dto;

public record VehicleResponse(
        Long id,
        Long proprietaireId,
        String proprietaireKeycloakId,
        String immatriculation,
        String vin,
        String marque,
        String modele,
        Integer annee,
        Integer kilometrage) {
}
