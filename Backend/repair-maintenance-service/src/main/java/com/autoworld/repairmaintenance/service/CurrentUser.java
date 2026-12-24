package com.autoworld.repairmaintenance.service;

import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

public final class CurrentUser {
    private CurrentUser() {}

    public static UUID id() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    public static boolean professional() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
            .anyMatch(role -> role.getAuthority().equals("ROLE_ADMIN") || role.getAuthority().equals("ROLE_PRO"));
    }

    public static void check(UUID owner) {
        if (!professional() && !id().equals(owner)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé");
        }
    }
}
