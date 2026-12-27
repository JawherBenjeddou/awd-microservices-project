package com.autoworld.profile.dto;

import java.util.UUID;

import com.autoworld.profile.domain.StatutVerification;
import com.autoworld.profile.domain.TypePro;

/** Search result line. distanceKm is set only for proximity searches. */
public record ProSummaryResponse(
        Long id,
        UUID publicId,
        String raisonSociale,
        TypePro type,
        String ville,
        String adresse,
        String telephone,
        Double latitude,
        Double longitude,
        Double noteMoyenne,
        Integer nombreAvis,
        StatutVerification statut,
        Double distanceKm) {
}
