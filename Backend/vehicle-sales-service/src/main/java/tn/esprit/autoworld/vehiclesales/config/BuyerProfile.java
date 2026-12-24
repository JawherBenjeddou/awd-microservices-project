package tn.esprit.autoworld.vehiclesales.config;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

public final class BuyerProfile {
    private BuyerProfile() {}

    public static Long id() {
        Jwt jwt = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Number id = jwt.getClaim("profile_id");
        if (id == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Profil manquant");
        return id.longValue();
    }

    public static void check(Long expected) {
        if (!id().equals(expected)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Profil différent");
    }
}
