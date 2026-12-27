package com.autoworld.profile.dto;

import com.autoworld.profile.domain.TypeCompte;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Email defaults to the Keycloak token email when omitted. */
public record CreateProfileRequest(
        @NotBlank @Size(max = 80) String nom,
        @NotBlank @Size(max = 80) String prenom,
        @Email @Size(max = 150) String email,
        @Size(max = 80) String ville,
        @Size(max = 30) String telephone,
        TypeCompte typeCompte) {
}
