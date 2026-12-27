package com.autoworld.profile.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PromotionRequest(
        @NotBlank @Size(max = 120) String titre,
        @Size(max = 500) String description,
        @Min(1) @Max(100) Integer pourcentageRemise,
        @NotNull LocalDate debut,
        @NotNull LocalDate fin) {
}
