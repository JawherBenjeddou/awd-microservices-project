package tn.esprit.autoworld.vehiclesales.service.impl;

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

	@Override
	public AnnonceVente create(AnnonceVente annonce) {
		if (annonce.getStatut() != null && STATUTS_WORKFLOW.contains(annonce.getStatut())) {
			throw new RegleMetierException("Une annonce ne peut pas etre creee " + annonce.getStatut()
					+ " : ce statut s'obtient en acceptant une offre puis en confirmant la vente");
		}
		// Ids come from the database, never from the request.
		annonce.setId(null);
		annonce.getVehicule().setId(null);
		// The vehicle is saved with the listing (cascade ALL).
		return annonceRepository.save(annonce);
	}

	@Override
	@Transactional(readOnly = true)
	public List<AnnonceVente> findAll() {
		return annonceRepository.findAll();
	}

	@Override
	@Transactional(readOnly = true)
	public AnnonceVente findById(Long id) {
		return annonceRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Listing " + id + " not found"));
	}

	@Override
	public AnnonceVente update(Long id, AnnonceVente annonce) {
		AnnonceVente existing = findById(id);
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
		return existing;
	}

	/**
	 * Async feature 3. The listing must be RESERVEE, which means an offer was accepted. It becomes
	 * VENDUE at the accepted price, and after the commit "vente.annonce.vendue" is published so MS6
	 * closes every conversation about it.
	 */
	@Override
	public AnnonceVente vendre(Long id) {
		AnnonceVente annonce = findById(id);
		if (annonce.getStatut() != StatutAnnonce.RESERVEE) {
			throw new RegleMetierException("Seule une annonce reservee peut etre vendue (statut actuel "
					+ annonce.getStatut() + ") : acceptez d'abord une offre");
		}
		OffreAchat acceptee = offreRepository.findFirstByAnnonceIdAndStatut(id, StatutOffre.ACCEPTEE)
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
