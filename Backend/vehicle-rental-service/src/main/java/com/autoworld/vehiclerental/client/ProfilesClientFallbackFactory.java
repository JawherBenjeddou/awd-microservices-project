package com.autoworld.vehiclerental.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.exception.ResourceNotFoundException;

import feign.FeignException;

/**
 * Fabrique de fallback de ProfilesClient. Elle reutilise ProfilesClientFallback (comportement inchange)
 * mais, contrairement a un simple "fallback", elle connait la cause de l'echec : une 404 de MS5
 * (agence inconnue) reste une 404 au lieu d'etre transformee en 503 "service indisponible".
 * Timeouts, connexion refusee, circuit ouvert et erreurs 5xx restent traites comme 503.
 */
@Component
public class ProfilesClientFallbackFactory implements FallbackFactory<ProfilesClient> {

	private static final Logger LOGGER = LoggerFactory.getLogger(ProfilesClientFallbackFactory.class);

	private final ProfilesClientFallback delegate;

	public ProfilesClientFallbackFactory(ProfilesClientFallback delegate) {
		this.delegate = delegate;
	}

	@Override
	public ProfilesClient create(Throwable cause) {
		return new ProfilesClient() {

			@Override
			public Boolean estVerifiee(Long agenceId) {
				return delegate.estVerifiee(agenceId);
			}

			@Override
			public VerificationStatusResponse statutVerification(Long agenceId) {
				return delegate.statutVerification(agenceId);
			}

			@Override
			public ProfessionalProfileResponse monAgence() {
				if (estIntrouvable(cause)) {
					throw new ResourceNotFoundException("Aucun profil professionnel pour ce compte dans MS5");
				}
				return delegate.monAgence();
			}

			@Override
			public ProfessionalProfileResponse profil(Long agenceId) {
				if (estIntrouvable(cause)) {
					throw new ResourceNotFoundException("Agence " + agenceId + " introuvable dans MS5");
				}
				LOGGER.warn("Appel MS5 GET /api/pros/{} en echec : {}", agenceId, cause == null ? "?" : cause.toString());
				return delegate.profil(agenceId);
			}
		};
	}

	static boolean estIntrouvable(Throwable cause) {
		Throwable courant = cause;
		for (int profondeur = 0; courant != null && profondeur < 10; profondeur++) {
			if (courant instanceof FeignException feign && feign.status() == 404) {
				return true;
			}
			courant = courant.getCause();
		}
		return false;
	}
}
