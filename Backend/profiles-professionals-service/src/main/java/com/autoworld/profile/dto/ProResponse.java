package com.autoworld.profile.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.autoworld.profile.domain.StatutVerification;
import com.autoworld.profile.domain.TypePro;

public record ProResponse(
        Long id,
        UUID publicId,
        Long proprietaireId,
        String raisonSociale,
        TypePro type,
        String description,
        String adresse,
        String ville,
        String telephone,
        Double latitude,
        Double longitude,
        Double noteMoyenne,
        Integer nombreAvis,
        StatutVerification statut,
        String motifDecision,
        Instant dateDecision,
        Instant createdAt,
        List<DocumentResponse> documents,
        List<HoraireDto> horaires,
        List<PromotionResponse> promotions) {
}
