package com.autoworld.vehiclerental.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.autoworld.vehiclerental.exception.ForbiddenOperationException;

/**
 * Identite de l'appelant, lue dans le jeton Keycloak. Le client d'une reservation est le profil
 * AutoWorld du compte : le claim "profile_id" (identifiant du profil dans MS5), le meme que MS1
 * utilise pour l'acheteur. Sans jeton (securite desactivee), aucune identite n'est imposee.
 */
public final class CurrentUser {

	private CurrentUser() {
	}

	private static JwtAuthenticationToken token() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		return auth instanceof JwtAuthenticationToken jwt ? jwt : null;
	}

	public static boolean authenticated() {
		return token() != null;
	}

	/** Identifiant du profil (MS5) du compte connecte ; null si l'API tourne sans securite. */
	public static String clientId() {
		JwtAuthenticationToken jwt = token();
		if (jwt == null) {
			return null;
		}
		Object profileId = jwt.getToken().getClaim("profile_id");
		if (profileId == null) {
			throw new ForbiddenOperationException("Aucun profil AutoWorld n'est associé à ce compte");
		}
		return profileId.toString();
	}

	private static boolean hasRole(String role) {
		JwtAuthenticationToken jwt = token();
		return jwt != null && jwt.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
	}

	public static boolean admin() {
		return hasRole("ROLE_ADMIN");
	}

	/** Agence de location ou administrateur : voit et traite les reservations des clients. */
	public static boolean gestionnaire() {
		return hasRole("ROLE_PRO") || admin();
	}
}
