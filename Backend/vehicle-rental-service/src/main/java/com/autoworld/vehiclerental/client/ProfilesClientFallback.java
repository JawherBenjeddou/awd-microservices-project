package com.autoworld.vehiclerental.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.exception.ServiceUnavailableException;
import com.autoworld.vehiclerental.repository.VerificationAgenceRepository;

@Component
public class ProfilesClientFallback implements ProfilesClient {

	private static final Logger LOGGER = LoggerFactory.getLogger(ProfilesClientFallback.class);

	private final VerificationAgenceRepository verificationRepository;

	public ProfilesClientFallback(VerificationAgenceRepository verificationRepository) {
		this.verificationRepository = verificationRepository;
	}

	@Override
	public Boolean estVerifiee(Long agenceId) {
		var locale = verificationRepository.findByAgenceId(agenceId);
		if (locale.isPresent()) {
			LOGGER.info("MS5 indisponible: statut agence {} résolu via base locale ({})",
					agenceId, locale.get().isVerifiee());
			return locale.get().isVerifiee();
		}

		LOGGER.warn("MS5 indisponible et aucun statut local connu pour l'agence {}", agenceId);
		throw new ServiceUnavailableException("Impossible de vérifier l'agence auprès de MS5");
	}

	/** MS5 injoignable : le dernier statut connu localement repond, sinon 503. */
	@Override
	public VerificationStatusResponse statutVerification(Long agenceId) {
		return new VerificationStatusResponse(agenceId, estVerifiee(agenceId), null, null, null);
	}

	@Override
	public ProfessionalProfileResponse monAgence() {
		throw new ServiceUnavailableException("Le service MS5 est indisponible : agence du compte non vérifiable");
	}

	@Override
	public ProfessionalProfileResponse profil(Long agenceId) {
		throw new ServiceUnavailableException("Le service MS5 est indisponible : profil de l'agence non disponible");
	}
}
