package com.autoworld.profile.dto;

import com.autoworld.profile.domain.TypePro;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Used to create (POST /api/pros) and update (PUT /api/pros/{id}) a professional profile. */
public record ProRequest(
        @NotBlank @Size(max = 150) String raisonSociale,
        @NotNull TypePro type,
        @Size(max = 1000) String description,
        @Size(max = 255) String adresse,
        @NotBlank @Size(max = 80) String ville,
        @Size(max = 30) String telephone,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude) {
}
