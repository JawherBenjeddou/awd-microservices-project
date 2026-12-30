package tn.esprit.autoworld.vehiclesales.service.impl;

import tn.esprit.autoworld.vehiclesales.config.BuyerProfile;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;
import tn.esprit.autoworld.vehiclesales.entity.StatutAnnonce;
import tn.esprit.autoworld.vehiclesales.entity.StatutOffre;
import tn.esprit.autoworld.vehiclesales.entity.Vehicule;
import tn.esprit.autoworld.vehiclesales.exception.RegleMetierException;
import tn.esprit.autoworld.vehiclesales.exception.ResourceNotFoundException;
import tn.esprit.autoworld.vehiclesales.messaging.event.AnnonceVendueEvent;
import tn.esprit.autoworld.vehiclesales.repository.AnnonceVenteRepository;
import tn.esprit.autoworld.vehiclesales.repository.OffreAchatRepository;
import tn.esprit.autoworld.vehiclesales.service.AnnonceVenteService;

@Service
@RequiredArgsConstructor
@Transactional
public class AnnonceVenteServiceImpl implements AnnonceVenteService {

	/** Reached only through the offer workflow, never set directly by POST or PUT. */
	private static final Set<StatutAnnonce> STATUTS_WORKFLOW = Set.of(StatutAnnonce.RESERVEE, StatutAnnonce.VENDUE);

	private final AnnonceVenteRepository annonceRepository;

	private final OffreAchatRepository offreRepository;

	private final ApplicationEventPublisher evenements;

    private final tn.esprit.autoworld.vehiclesales.client.ProfileClient profiles;

    private void checkProfessional(AnnonceVente listing) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (listing.getStatut() != StatutAnnonce.PUBLIEE ||
                auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_PRO"))) return;
        try {
            if (profiles.verified(listing.getVendeurId())) return;
        } catch (feign.FeignException unavailable) {
            // Keep the draft for a later publication attempt.
        }
        listing.setStatut(StatutAnnonce.BROUILLON);
    }

	@Override
	public AnnonceVente create(AnnonceVente annonce) {
        BuyerProfile.check(annonce.getVendeurId());
		if (annonce.getStatut() != null && STATUTS_WORKFLOW.contains(annonce.getStatut())) {
			throw new RegleMetierException("Une annonce ne peut pas etre creee " + annonce.getStatut()
					+ " : ce statut s'obtient en acceptant une offre puis en confirmant la vente");
		}
		// Ids come from the database, never from the request.
		checkProfessional(annonce);
		annonce.setId(null);
		annonce.getVehicule().setId(null);
		// The vehicle is saved with the listing (cascade ALL).
		return annonceRepository.save(annonce);
	}

	@Override
	@Transactional(readOnly = true)
	public List<AnnonceVente> findAll() {
		Long user = BuyerProfile.id();
        return annonceRepository.findAll().stream().filter(a -> a.getStatut() != StatutAnnonce.BROUILLON
                || user.equals(a.getVendeurId())).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public AnnonceVente findById(Long id) {
		AnnonceVente listing = annonceRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Listing " + id + " not found"));
        if (listing.getStatut() == StatutAnnonce.BROUILLON) BuyerProfile.check(listing.getVendeurId());
        return listing;
    }

    @Override
    public AnnonceVente lock(Long id) {
        return annonceRepository.lockById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce introuvable"));
    }

    @Override
    public AnnonceVente update(Long id, AnnonceVente annonce) {
		AnnonceVente existing = lock(id);
        BuyerProfile.check(existing.getVendeurId());
        BuyerProfile.check(annonce.getVendeurId());
        if (STATUTS_WORKFLOW.contains(existing.getStatut()))
            throw new RegleMetierException("Annonce réservée ou vendue");
        // RETIREE is also what a seller chooses to pause a listing, and undoes with a PUT.
        // The decision of the moderation is not the seller's to undo.
        if (Boolean.TRUE.equals(existing.getRetireeParModeration()))
            throw new RegleMetierException("Annonce retirée par la modération : elle ne peut plus être modifiée ni remise en ligne");
		if (annonce.getStatut() != null && annonce.getStatut() != existing.getStatut()
				&& STATUTS_WORKFLOW.contains(annonce.getStatut())) {
			throw new RegleMetierException("Le statut " + annonce.getStatut() + " ne se modifie pas par PUT : "
					+ "acceptez une offre (RESERVEE) puis confirmez la vente (VENDUE)");
		}
		existing.setVendeurId(annonce.getVendeurId());
		existing.setTitre(annonce.getTitre());
		existing.setDescription(annonce.getDescription());
		existing.setPrix(annonce.getPrix());
		existing.setNegociable(annonce.isNegociable());
		if (annonce.getStatut() != null) {
			existing.setStatut(annonce.getStatut());
		}

		Vehicule vehicule = existing.getVehicule();
		vehicule.setMarque(annonce.getVehicule().getMarque());
		vehicule.setModele(annonce.getVehicule().getModele());
		vehicule.setAnnee(annonce.getVehicule().getAnnee());
		vehicule.setKilometrage(annonce.getVehicule().getKilometrage());
		vehicule.setCarburant(annonce.getVehicule().getCarburant());
		vehicule.setImmatriculation(annonce.getVehicule().getImmatriculation());

		// "existing" is a managed entity: the changes are written when the transaction commits.
		checkProfessional(existing);
		return existing;
	}

	/**
	 * Async feature 3. The listing must be RESERVEE, which means an offer was accepted. It becomes
	 * VENDUE at the accepted price, and after the commit "vente.annonce.vendue" is published so MS6
	 * closes every conversation about it.
	 */
	@Override
	public AnnonceVente vendre(Long id) {
		AnnonceVente annonce = lock(id);
        BuyerProfile.check(annonce.getVendeurId());
		if (annonce.getStatut() != StatutAnnonce.RESERVEE) {
			throw new RegleMetierException("Seule une annonce reservee peut etre vendue (statut actuel "
					+ annonce.getStatut() + ") : acceptez d'abord une offre");
		}
		OffreAchat acceptee = offreRepository.findFirstByAnnonce_IdAndStatut(id, StatutOffre.ACCEPTEE)
				.orElseThrow(() -> new RegleMetierException("L'annonce " + id + " n'a aucune offre acceptee"));

		annonce.setStatut(StatutAnnonce.VENDUE);
		evenements.publishEvent(new AnnonceVendueEvent(UUID.randomUUID().toString(), annonce.getId(),
				annonce.getTitre(), annonce.getVendeurId(), acceptee.getAcheteurId(), acceptee.getMontant(),
				LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)));
		return annonce;
	}

	@Override
	public void delete(Long id) {
		annonceRepository.delete(findById(id));
	}
}
