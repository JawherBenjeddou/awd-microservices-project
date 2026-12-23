package com.autoworld.professional.dto;

import com.autoworld.professional.entity.StatutVerification;

import jakarta.validation.constraints.NotNull;

public record VerificationRequest(@NotNull StatutVerification statut) {
}
