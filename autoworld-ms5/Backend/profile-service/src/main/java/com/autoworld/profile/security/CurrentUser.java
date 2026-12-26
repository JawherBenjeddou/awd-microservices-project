package com.autoworld.profile.security;

import org.springframework.security.oauth2.jwt.Jwt;

/** Identity extracted from the Keycloak access token. */
public record CurrentUser(
        String keycloakId,
        String email,
        String prenom,
        String nom,
        String username,
        boolean admin) {

    public static CurrentUser from(Jwt jwt, boolean admin) {
        return new CurrentUser(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("given_name"),
                jwt.getClaimAsString("family_name"),
                jwt.getClaimAsString("preferred_username"),
                admin);
    }
}
