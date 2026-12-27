package com.autoworld.profile.dto;

import java.time.Instant;

import com.autoworld.profile.domain.TypeCompte;

public record ProfileResponse(
        Long id,
        String keycloakId,
        String nom,
        String prenom,
        String email,
        String ville,
        String telephone,
        TypeCompte typeCompte,
        Long profilProId,
        Instant createdAt) {
}
