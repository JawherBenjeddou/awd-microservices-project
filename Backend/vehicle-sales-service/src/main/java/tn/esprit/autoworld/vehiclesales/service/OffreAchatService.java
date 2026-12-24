package tn.esprit.autoworld.vehiclesales.service;

import java.util.List;

import tn.esprit.autoworld.vehiclesales.client.dto.ProfileDto;
import tn.esprit.autoworld.vehiclesales.dto.OffreAchatDetails;
import tn.esprit.autoworld.vehiclesales.dto.OffreAchatRequest;
import tn.esprit.autoworld.vehiclesales.dto.OffreAchatUpdateRequest;
import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;

public interface OffreAchatService {

	/** Demo of the workshop: one profile read from MS5 through OpenFeign. */
	ProfileDto findProfile(Long profileId);

	/** All offers, optionally filtered by buyer and/or listing. */
	List<OffreAchat> findAll(Long acheteurId, Long annonceId);

	/** One offer with its listing and the buyer and seller profiles from MS5. */
	OffreAchatDetails findDetails(Long id);

	/** Makes an offer, applying rules 1 to 5. */
	OffreAchat create(OffreAchatRequest request);

	/** Changes the amount, the message or the date of an offer. */
	OffreAchat update(Long id, OffreAchatUpdateRequest request);

	void delete(Long id);
}
