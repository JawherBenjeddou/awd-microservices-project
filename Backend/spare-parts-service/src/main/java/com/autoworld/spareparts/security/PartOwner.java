package com.autoworld.spareparts.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component("partOwner")
public class PartOwner {
    public boolean allows(Authentication authentication, Long requested) {
        if (authentication.getAuthorities().stream().anyMatch(role -> role.getAuthority().equals("ROLE_ADMIN"))) {
            return true;
        }
        if (!(authentication instanceof JwtAuthenticationToken token) || requested == null) return false;
        return requested.toString().equals(token.getToken().getClaimAsString("profile_id"));
    }
}
