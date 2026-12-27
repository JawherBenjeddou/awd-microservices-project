package com.autoworld.profile.dto;

import com.autoworld.profile.domain.StatutVerification;
import com.autoworld.profile.domain.TypePro;

/** Answer to MS1 / MS2: "is this pro verified?" */
public record VerifiedStatusResponse(
        Long proId,
        String keycloakId,
        boolean verified,
        StatutVerification statut,
        TypePro type,
        String raisonSociale) {
}
