package tn.esprit.autoworld.vehiclesales.service.impl;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import tn.esprit.autoworld.vehiclesales.client.ProfileClient;
import tn.esprit.autoworld.vehiclesales.client.dto.ProfileDto;
import tn.esprit.autoworld.vehiclesales.dto.OffreAchatDetails;
import tn.esprit.autoworld.vehiclesales.dto.OffreAchatRequest;
import tn.esprit.autoworld.vehiclesales.dto.OffreAchatUpdateRequest;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;
import tn.esprit.autoworld.vehiclesales.entity.StatutAnnonce;
import tn.esprit.autoworld.vehiclesales.exception.BadRequestException;
import tn.esprit.autoworld.vehiclesales.exception.ConflictException;
import tn.esprit.autoworld.vehiclesales.exception.ResourceNotFoundException;
import tn.esprit.autoworld.vehiclesales.repository.AnnonceVenteRepository;
import tn.esprit.autoworld.vehiclesales.repository.OffreAchatRepository;
import tn.esprit.autoworld.vehiclesales.service.OffreAchatService;

@Service
@RequiredArgsConstructor
public class OffreAchatServiceImpl implements OffreAchatService {

	private final OffreAchatRepository offreRepository;
	private final AnnonceVenteRepository annonceRepository;
	private final ProfileClient profileClient;

	@Override
	public ProfileDto findProfile(Long profileId) {
		// A 404 from MS5 propagates as FeignException.NotFound -> 404 (GlobalExceptionHandler)
		return profileClient.findById(profileId);
	}

	@Override
	@Transactional(readOnly = true)
	public List<OffreAchat> findAll(Long acheteurId, Long annonceId) {
		if (acheteurId != null && annonceId != null) {
			return offreRepository.findByAcheteurIdAndAnnonce_Id(acheteurId, annonceId);
		}
		if (acheteurId != null) {
			return offreRepository.findByAcheteurId(acheteurId);
		}
		if (annonceId != null) {
			return offreRepository.findByAnnonce_Id(annonceId);
		}
		return offreRepository.findAll();
	}

	@Override
	@Transactional(readOnly = true)
	public OffreAchatDetails findDetails(Long id) {
		OffreAchat offre = findOffre(id);
		// The LAZY association is a Hibernate proxy that Jackson cannot serialize: load the real object
		AnnonceVente annonce = (AnnonceVente) Hibernate.unproxy(offre.getAnnonce());
		// Two OpenFeign calls to MS5: the buyer and the seller
		ProfileDto acheteur = profileOrNull(offre.getAcheteurId());
		ProfileDto vendeur = profileOrNull(annonce.getVendeurId());
		return new OffreAchatDetails(offre, annonce, acheteur, vendeur);
	}

	@Override
	@Transactional
	public OffreAchat create(OffreAchatRequest request) {
		// Rule 1: the buyer must exist in MS5, otherwise 404
		requireProfile(request.acheteurId());

		// Rule 2: the listing must exist, otherwise 404
		AnnonceVente annonce = annonceRepository.findById(request.annonceId())
				.orElseThrow(() -> new ResourceNotFoundException("Listing " + request.annonceId() + " not found"));

		// Rule 3: the listing must be published (open to offers), otherwise 409
		if (annonce.getStatut() != StatutAnnonce.PUBLIEE) {
			throw new ConflictException("Listing " + annonce.getId() + " is not open to offers (status "
					+ annonce.getStatut() + ")");
		}

		// Rule 4: one offer per buyer and listing, otherwise 409
		if (offreRepository.existsByAcheteurIdAndAnnonce_Id(request.acheteurId(), request.annonceId())) {
			throw new ConflictException("Buyer " + request.acheteurId() + " already made an offer on listing "
					+ request.annonceId());
		}

		// Rule 5: the offer date cannot be in the future, otherwise 400 (now when missing)
		checkNotInFuture(request.dateOffre());

		OffreAchat offre = OffreAchat.builder()
				.acheteurId(request.acheteurId())
				.montant(request.montant())
				.message(request.message())
				.dateOffre(truncate(request.dateOffre()))
				.annonce(annonce)
				.build();
		// saveAndFlush: a concurrent duplicate hits the unique constraint here -> 409
		return offreRepository.saveAndFlush(offre);
	}

	@Override
	@Transactional
	public OffreAchat update(Long id, OffreAchatUpdateRequest request) {
		OffreAchat offre = findOffre(id);
		if (request.montant() != null) {
			offre.setMontant(request.montant());
		}
		if (request.message() != null) {
			offre.setMessage(request.message());
		}
		if (request.dateOffre() != null) {
			checkNotInFuture(request.dateOffre());
			offre.setDateOffre(truncate(request.dateOffre()));
		}
		return offre;
	}

	@Override
	@Transactional
	public void delete(Long id) {
		offreRepository.delete(findOffre(id));
	}

	private OffreAchat findOffre(Long id) {
		return offreRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Offer " + id + " not found"));
	}

	/** Rule 1: turns the remote 404 into a clear message. Other remote errors propagate (503/502). */
	private void requireProfile(Long profileId) {
		try {
			profileClient.findById(profileId);
		} catch (FeignException.NotFound ex) {
			throw new ResourceNotFoundException("Buyer profile " + profileId + " not found in MS5");
		}
	}

	/** Used to enrich a response: an unknown profile shows as null instead of failing. */
	private ProfileDto profileOrNull(Long profileId) {
		try {
			return profileClient.findById(profileId);
		} catch (FeignException.NotFound ex) {
			return null;
		}
	}

	private static void checkNotInFuture(LocalDateTime date) {
		if (date != null && date.isAfter(LocalDateTime.now())) {
			throw new BadRequestException("dateOffre cannot be in the future");
		}
	}

	private static LocalDateTime truncate(LocalDateTime date) {
		return date == null ? null : date.truncatedTo(ChronoUnit.SECONDS);
	}
}
