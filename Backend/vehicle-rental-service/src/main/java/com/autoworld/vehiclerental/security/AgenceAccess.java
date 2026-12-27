package com.autoworld.vehiclerental.security;

import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.client.ProfessionalProfileResponse;
import com.autoworld.vehiclerental.client.ProfilesClient;
import com.autoworld.vehiclerental.exception.ForbiddenOperationException;
import com.autoworld.vehiclerental.exception.ResourceNotFoundException;

/**
 * Un professionnel ne gere que le parc et les reservations de l'agence qu'il possede dans MS5
 * (GET /api/pros/me avec son jeton). Un administrateur gere toutes les agences.
 */
@Component
public class AgenceAccess {

	private final ProfilesClient profilesClient;

	public AgenceAccess(ProfilesClient profilesClient) {
		this.profilesClient = profilesClient;
	}

	public void verifier(Long agenceId) {
		Long mienne = agenceDuCompte();
		if (mienne != null && !mienne.equals(agenceId)) {
			throw new ForbiddenOperationException("Ce véhicule appartient à une autre agence");
		}
	}

	/** Agence a laquelle le compte est limite ; null = aucune limite (administrateur, client, sans securite). */
	public Long agenceDuCompte() {
		if (!CurrentUser.authenticated() || CurrentUser.admin() || !CurrentUser.gestionnaire()) {
			return null;
		}
		try {
			ProfessionalProfileResponse mienne = profilesClient.monAgence();
			if (mienne != null && mienne.id() != null) {
				return mienne.id();
			}
		}
		catch (ResourceNotFoundException exception) {
			// pas de profil professionnel dans MS5
		}
		throw new ForbiddenOperationException("Aucune agence n'est associée à ce compte");
	}
}
