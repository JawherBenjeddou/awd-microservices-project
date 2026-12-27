package tn.esprit.autoworld.vehiclesales.service.impl;

import tn.esprit.autoworld.vehiclesales.config.BuyerProfile;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tn.esprit.autoworld.vehiclesales.client.AppelDistant;
import tn.esprit.autoworld.vehiclesales.client.MessagerieClient;
import tn.esprit.autoworld.vehiclesales.client.ReparationClient;
import tn.esprit.autoworld.vehiclesales.client.dto.ConversationDto;
import tn.esprit.autoworld.vehiclesales.client.dto.DemandeReparationDto;
import tn.esprit.autoworld.vehiclesales.client.dto.MessageSystemeRequest;
import tn.esprit.autoworld.vehiclesales.client.dto.NouvelleDemandeReparationDto;
import tn.esprit.autoworld.vehiclesales.client.dto.OuvertureConversationRequest;
import tn.esprit.autoworld.vehiclesales.client.dto.OuvertureConversationResponse;
import tn.esprit.autoworld.vehiclesales.client.dto.PrestationGarageDto;
import tn.esprit.autoworld.vehiclesales.client.dto.VehiculeReparationDto;
import tn.esprit.autoworld.vehiclesales.dto.ContactRequest;
import tn.esprit.autoworld.vehiclesales.dto.ContactResponse;
import tn.esprit.autoworld.vehiclesales.dto.InspectionRequest;
import tn.esprit.autoworld.vehiclesales.dto.InspectionResponse;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.Vehicule;
import tn.esprit.autoworld.vehiclesales.exception.RegleMetierException;
import tn.esprit.autoworld.vehiclesales.exception.ResourceNotFoundException;
import tn.esprit.autoworld.vehiclesales.service.AnnonceVenteService;
import tn.esprit.autoworld.vehiclesales.service.MiseEnRelationService;

@Service
@RequiredArgsConstructor
@Slf4j
public class MiseEnRelationServiceImpl implements MiseEnRelationService {

	private final AnnonceVenteService annonceService;

	private final ReparationClient reparationClient;

	private final MessagerieClient messagerieClient;

	/**
	 * Sync feature 2 (MS6). The listing must still be on sale and the buyer must not be the seller.
	 * MS6 returns the existing conversation if this buyer already contacted the seller about this
	 * listing, so contacting twice never creates two conversations.
	 */
	@Override
	public ContactResponse contacterVendeur(Long annonceId, ContactRequest request) {
		AnnonceVente annonce = annonceService.findById(annonceId);
		ReglesVente.verifierVisible(annonce);
		BuyerProfile.check(request.acheteurId());
		ReglesVente.verifierAcheteur(annonce, request.acheteurId());

		OuvertureConversationResponse reponse = AppelDistant.executer(AppelDistant.MS6,
				() -> messagerieClient.ouvrirConversation(new OuvertureConversationRequest(annonce.getId(),
						annonce.getTitre(), annonce.getVendeurId(), request.acheteurId(), request.message())));

		ConversationDto conversation = reponse.conversation();
		return new ContactResponse(conversation.id(), reponse.nouvelle(), annonce.getId(), annonce.getVendeurId(),
				request.acheteurId(), conversation.statut());
	}

	/**
	 * Sync feature 3 (MS3 + MS6).
	 * <ol>
	 * <li>MS1 checks the listing is on sale and the buyer is not the seller;</li>
	 * <li>MS3: the chosen garage service must exist and be active;</li>
	 * <li>MS3: an inspection request is created with the vehicle of the listing, for the buyer;</li>
	 * <li>MS6: the seller is told in the buyer/seller conversation, with the MS3 reference.</li>
	 * </ol>
	 * If step 4 fails, the request created at step 3 is deleted (compensation), so the garage never
	 * receives an inspection the seller does not know about.
	 */
	@Override
	public InspectionResponse demanderInspection(Long annonceId, InspectionRequest request) {
		AnnonceVente annonce = annonceService.findById(annonceId);
		ReglesVente.verifierVisible(annonce);
		BuyerProfile.check(request.acheteurId());
		ReglesVente.verifierAcheteur(annonce, request.acheteurId());

		PrestationGarageDto prestation;
		try {
			prestation = AppelDistant.executer(AppelDistant.MS3,
					() -> reparationClient.trouverPrestation(request.garageServiceId()));
		}
		catch (FeignException.NotFound ex) {
			throw new ResourceNotFoundException("Prestation " + request.garageServiceId() + " introuvable dans MS3");
		}
		if (!prestation.active()) {
			throw new RegleMetierException("La prestation \"" + prestation.name() + "\" n'est plus proposee par le garage");
		}

		Vehicule vehicule = annonce.getVehicule();
		String description = DemandeReparationDto.PREFIXE_INSPECTION + " - annonce #" + annonce.getId() + " ("
				+ annonce.getTitre() + ")"
				+ (StringUtils.hasText(request.commentaire()) ? " : " + request.commentaire().trim() : "");
		NouvelleDemandeReparationDto nouvelleDemande = new NouvelleDemandeReparationDto(
				NouvelleDemandeReparationDto.uuidUtilisateur(request.acheteurId()), prestation.garageId(), annonce.getId(), description,
				"LOW", prestation.id(), new VehiculeReparationDto(vehicule.getMarque(), vehicule.getModele(),
						vehicule.getAnnee(), vehicule.getImmatriculation(), vehicule.getKilometrage()));
		DemandeReparationDto demande = AppelDistant.executer(AppelDistant.MS3,
				() -> reparationClient.creerDemande(nouvelleDemande));

		String contenu = "L'acheteur a demande une inspection avant achat : " + prestation.name() + " ("
				+ ReglesVente.montant(prestation.basePrice()) + " " + prestation.currency()
				+ ") chez un garage partenaire. Reference MS3 : " + demande.id()
				+ ". Merci de convenir d'un rendez-vous pour presenter le vehicule.";
		ConversationDto conversation;
		try {
			conversation = AppelDistant.executer(AppelDistant.MS6,
					() -> messagerieClient.envoyerMessageSysteme(new MessageSystemeRequest(annonce.getId(),
							annonce.getTitre(), annonce.getVendeurId(), request.acheteurId(), contenu)));
		}
		catch (RuntimeException ex) {
			compenser(demande);
			throw ex;
		}

		return new InspectionResponse(demande.id(), demande.status(), prestation.garageId(), prestation.name(),
				prestation.basePrice(), prestation.currency(), conversation.id());
	}

	/** Undoes the inspection request in MS3 when the seller could not be told. */
	private void compenser(DemandeReparationDto demande) {
		try {
			reparationClient.supprimerDemande(demande.id());
			log.warn("[Compensation] Demande d'inspection {} supprimee dans MS3 : MS6 n'a pas pu prevenir le vendeur",
					demande.id());
		}
		catch (RuntimeException ex) {
			log.error("[Compensation] Echec de la suppression de la demande {} dans MS3 : {}", demande.id(),
					ex.getMessage());
		}
	}
}
