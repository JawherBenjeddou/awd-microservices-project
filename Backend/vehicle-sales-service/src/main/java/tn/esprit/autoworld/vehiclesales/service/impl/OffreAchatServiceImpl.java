package tn.esprit.autoworld.vehiclesales.service.impl;

import tn.esprit.autoworld.vehiclesales.config.BuyerProfile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tn.esprit.autoworld.vehiclesales.client.AppelDistant;
import tn.esprit.autoworld.vehiclesales.client.MessagerieClient;
import tn.esprit.autoworld.vehiclesales.client.dto.ConversationDto;
import tn.esprit.autoworld.vehiclesales.client.dto.DemandeReparationDto;
import tn.esprit.autoworld.vehiclesales.client.dto.MessageSystemeRequest;
import tn.esprit.autoworld.vehiclesales.dto.AcceptationOffreResponse;
import tn.esprit.autoworld.vehiclesales.dto.OffreRequest;
import tn.esprit.autoworld.vehiclesales.dto.OffreResponse;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;
import tn.esprit.autoworld.vehiclesales.entity.StatutAnnonce;
import tn.esprit.autoworld.vehiclesales.entity.StatutOffre;
import tn.esprit.autoworld.vehiclesales.exception.RegleMetierException;
import tn.esprit.autoworld.vehiclesales.exception.ResourceNotFoundException;
import tn.esprit.autoworld.vehiclesales.messaging.event.OffreAccepteeEvent;
import tn.esprit.autoworld.vehiclesales.messaging.event.OffreAccepteeEvent.OffreRefusee;
import tn.esprit.autoworld.vehiclesales.messaging.event.OffreCreeeEvent;
import tn.esprit.autoworld.vehiclesales.repository.OffreAchatRepository;
import tn.esprit.autoworld.vehiclesales.service.AnnonceVenteService;
import tn.esprit.autoworld.vehiclesales.service.HistoriqueEntretienService;
import tn.esprit.autoworld.vehiclesales.service.OffreAchatService;

@Service
@RequiredArgsConstructor
@Transactional
public class OffreAchatServiceImpl implements OffreAchatService {

	/** A negotiable price can be discussed down to 70 % of the asking price, not below. */
	private static final BigDecimal OFFRE_MINIMUM = new BigDecimal("0.70");

	private final AnnonceVenteService annonceService;

	private final HistoriqueEntretienService historiqueService;

	private final OffreAchatRepository offreRepository;

	private final MessagerieClient messagerieClient;

	private final ApplicationEventPublisher evenements;

	/**
	 * Async feature 1. Rules:
	 * <ul>
	 * <li>the listing is PUBLIEE and the buyer is not the seller;</li>
	 * <li>the offer is not above the asking price;</li>
	 * <li>price not negotiable: the offer must equal the asking price;</li>
	 * <li>negotiable: at least 70 % of the asking price;</li>
	 * <li>one pending offer per buyer: a new offer replaces the previous one, which becomes
	 * EXPIREE.</li>
	 * </ul>
	 * After the commit, "vente.offre.creee" is published; MS6 posts the offer in the chat.
	 */
	@Override
	public OffreResponse faireOffre(Long annonceId, OffreRequest request) {
		AnnonceVente annonce = annonceService.lock(annonceId);
		if (annonce.getStatut() != StatutAnnonce.PUBLIEE) {
			throw new RegleMetierException("L'annonce " + annonceId + " n'accepte pas d'offre (statut "
					+ annonce.getStatut() + ")");
		}
		BuyerProfile.check(request.acheteurId());
		ReglesVente.verifierAcheteur(annonce, request.acheteurId());

		BigDecimal prix = annonce.getPrix();
		BigDecimal montant = request.montant();
		if (montant.compareTo(prix) > 0) {
			throw new RegleMetierException("L'offre (" + ReglesVente.montant(montant) + ") depasse le prix affiche ("
					+ ReglesVente.montant(prix) + ")");
		}
		if (!annonce.isNegociable() && montant.compareTo(prix) != 0) {
			throw new RegleMetierException("Prix non negociable : l'offre doit etre egale au prix affiche ("
					+ ReglesVente.montant(prix) + ")");
		}
		BigDecimal minimum = prix.multiply(OFFRE_MINIMUM).setScale(2, RoundingMode.HALF_UP);
		if (montant.compareTo(minimum) < 0) {
			throw new RegleMetierException("Offre trop basse : le minimum est 70 % du prix affiche, soit "
					+ ReglesVente.montant(minimum));
		}

		offreRepository.findByAnnonce_IdAndAcheteurIdAndStatut(annonceId, request.acheteurId(), StatutOffre.EN_ATTENTE)
				.forEach(ancienne -> ancienne.setStatut(StatutOffre.EXPIREE));

		OffreAchat offre = offreRepository.save(OffreAchat.builder()
				.annonce(annonce)
				.acheteurId(request.acheteurId())
				.montant(montant)
				.message(request.message())
				.build());

		BigDecimal ecart = montant.subtract(prix).multiply(BigDecimal.valueOf(100)).divide(prix, 1, RoundingMode.HALF_UP);
		evenements.publishEvent(new OffreCreeeEvent(UUID.randomUUID().toString(), offre.getId(), annonce.getId(),
				annonce.getTitre(), prix, annonce.getVendeurId(), offre.getAcheteurId(), montant, ecart,
				offre.getMessage(), offre.getDateOffre()));
		return OffreResponse.from(offre);
	}

	@Override
	@Transactional(readOnly = true)
	public List<OffreResponse> offres(Long annonceId) {
		Long seller = annonceService.findById(annonceId).getVendeurId();
        Long viewer = BuyerProfile.id();
        return offreRepository.findByAnnonce_IdOrderByDateOffreDesc(annonceId).stream()
                .filter(o -> viewer.equals(seller) || viewer.equals(o.getAcheteurId()))
                .map(OffreResponse::from).toList();
	}

	/**
	 * Sync feature 4 (MS3 + MS6) followed by async feature 2.
	 * <ol>
	 * <li>MS1: the listing is PUBLIEE and the offer is EN_ATTENTE;</li>
	 * <li>MS3: the car must not be at the garage (repair ACCEPTED or IN_PROGRESS): the seller cannot
	 * promise a car that is being repaired;</li>
	 * <li>MS1: offer ACCEPTEE, every other pending offer REFUSEE, listing RESERVEE;</li>
	 * <li>MS6: the buyer is told in the conversation. This call runs inside the transaction: if MS6
	 * fails, nothing is saved and the seller can retry;</li>
	 * <li>after the commit, "vente.offre.acceptee" is published so MS6 tells the refused buyers.</li>
	 * </ol>
	 */
	@Override
	public AcceptationOffreResponse accepter(Long annonceId, Long offreId) {
        AnnonceVente annonce = annonceService.lock(annonceId);
        BuyerProfile.check(annonce.getVendeurId());
		if (annonce.getStatut() != StatutAnnonce.PUBLIEE) {
			throw new RegleMetierException("Seule une annonce publiee peut accepter une offre (statut actuel "
					+ annonce.getStatut() + ")");
		}
		OffreAchat offre = trouverOffre(annonceId, offreId);
		if (offre.getStatut() != StatutOffre.EN_ATTENTE) {
			throw new RegleMetierException("L'offre " + offreId + " a deja ete traitee (statut " + offre.getStatut() + ")");
		}

		historiqueService.interventionsDuVehicule(annonce).stream()
				.filter(DemandeReparationDto::estReparation)
				.filter(DemandeReparationDto::estEnAtelier)
				.findFirst()
				.ifPresent(reparation -> {
					throw new RegleMetierException("Le vehicule est en reparation (demande MS3 " + reparation.id()
							+ ", statut " + reparation.status() + ") : impossible de reserver la vente avant la fin des travaux");
				});

		offre.setStatut(StatutOffre.ACCEPTEE);
		List<OffreAchat> refusees = offreRepository.findByAnnonce_IdAndStatut(annonceId, StatutOffre.EN_ATTENTE).stream()
				.filter(autre -> !autre.getId().equals(offreId))
				.toList();
		refusees.forEach(autre -> autre.setStatut(StatutOffre.REFUSEE));
		annonce.setStatut(StatutAnnonce.RESERVEE);

		String contenu = "Bonne nouvelle : le vendeur a accepte votre offre de " + ReglesVente.montant(offre.getMontant())
				+ " TND pour \"" + annonce.getTitre() + "\". L'annonce est reservee pour vous : convenez ici du "
				+ "rendez-vous de remise du vehicule.";
		ConversationDto conversation = AppelDistant.executer(AppelDistant.MS6,
				() -> messagerieClient.envoyerMessageSysteme(new MessageSystemeRequest(annonce.getId(),
						annonce.getTitre(), annonce.getVendeurId(), offre.getAcheteurId(), contenu)));

		evenements.publishEvent(new OffreAccepteeEvent(UUID.randomUUID().toString(), annonce.getId(),
				annonce.getTitre(), annonce.getVendeurId(), offre.getId(), offre.getAcheteurId(), offre.getMontant(),
				refusees.stream().map(r -> new OffreRefusee(r.getId(), r.getAcheteurId(), r.getMontant())).toList(),
				LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)));

		return new AcceptationOffreResponse(OffreResponse.from(offre), annonce.getStatut(), refusees.size(),
				conversation.id());
	}

	@Override
	public OffreResponse refuser(Long annonceId, Long offreId) {
        BuyerProfile.check(annonceService.lock(annonceId).getVendeurId());
		OffreAchat offre = trouverOffre(annonceId, offreId);
		if (offre.getStatut() != StatutOffre.EN_ATTENTE) {
			throw new RegleMetierException("L'offre " + offreId + " a deja ete traitee (statut " + offre.getStatut() + ")");
		}
		offre.setStatut(StatutOffre.REFUSEE);
		return OffreResponse.from(offre);
	}

	private OffreAchat trouverOffre(Long annonceId, Long offreId) {
		return offreRepository.findByIdAndAnnonce_Id(offreId, annonceId)
				.orElseThrow(() -> new ResourceNotFoundException("Offre " + offreId + " introuvable sur l'annonce " + annonceId));
	}
}
