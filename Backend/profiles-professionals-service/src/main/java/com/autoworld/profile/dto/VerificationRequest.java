package com.autoworld.profile.dto;

import com.autoworld.profile.domain.StatutVerification;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Admin decision. motif is required for REJETE and SUSPENDU. */
public record VerificationRequest(
        @NotNull StatutVerification statut,
        @Size(max = 500) String motif) {
}
