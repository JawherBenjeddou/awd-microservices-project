package com.autoworld.profile.dto;

import java.time.LocalDate;

public record PromotionResponse(
        Long id,
        String titre,
        String description,
        Integer pourcentageRemise,
        LocalDate debut,
        LocalDate fin,
        boolean active,
        boolean enCours) {
}
