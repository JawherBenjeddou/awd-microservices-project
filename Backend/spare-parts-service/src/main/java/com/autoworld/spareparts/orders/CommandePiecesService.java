package com.autoworld.spareparts.orders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.autoworld.spareparts.api.OrderDtos.CommandeVue;
import com.autoworld.spareparts.api.OrderDtos.DemandeExpedition;
import com.autoworld.spareparts.api.OrderDtos.ExpeditionVue;
import com.autoworld.spareparts.api.OrderDtos.LigneVue;
import com.autoworld.spareparts.api.OrderDtos.NouvelleCommande;
import com.autoworld.spareparts.domain.CommandePieces;
import com.autoworld.spareparts.domain.Expedition;
import com.autoworld.spareparts.domain.OffrePiece;
import com.autoworld.spareparts.domain.StatutCommande;
import com.autoworld.spareparts.repository.CommandePiecesRepository;
import com.autoworld.spareparts.repository.OffrePieceRepository;
import com.autoworld.spareparts.events.PartsEvents;
import com.autoworld.spareparts.catalogue.CatalogueService;
import com.autoworld.spareparts.integration.Payments;
import com.autoworld.spareparts.integration.VehicleProviders;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CommandePiecesService {

    private static final BigDecimal MONTANT_MAXIMAL = new BigDecimal("9999999999.99");

    private final CommandePiecesRepository commandes;
    private final OffrePieceRepository offres;
    private final PartsEvents events;
    private final CatalogueService catalogue;
    private final VehicleProviders providers;
    private final Payments payments;

    public CommandePiecesService(CommandePiecesRepository commandes, OffrePieceRepository offres,
            PartsEvents events, CatalogueService catalogue, VehicleProviders providers, Payments payments) {
        this.commandes = commandes;
        this.offres = offres;
        this.events = events;
        this.catalogue = catalogue;
        this.providers = providers;
        this.payments = payments;
    }

    /**
     * Enregistre la commande en attente de paiement et ouvre son paiement dans MS6. Aucun stock n'est
     * réservé : il est retiré quand MS6 publie PaymentCompleted. Si MS6 ne répond pas, la transaction
     * est annulée et rien n'est écrit.
     */
    @Transactional
    public CommandeVue commander(NouvelleCommande demande) {
        Map<Long, Long> quantites = new HashMap<>();
        demande.lignes().forEach(ligne -> quantites.merge(ligne.offreId(), ligne.quantite().longValue(), Long::sum));
        List<OffrePiece> disponibles = offres.findAllById(quantites.keySet());
        if (disponibles.size() != quantites.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Une offre demandée est inconnue.");
        }
        BigDecimal total = BigDecimal.ZERO;
        for (OffrePiece offre : disponibles) {
            long quantite = quantites.get(offre.id());
            if (!offre.active() || offre.stock() < quantite) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock insuffisant pour l’offre " + offre.id());
            }
            total = total.add(offre.prix().multiply(BigDecimal.valueOf(quantite)));
        }
        if (total.compareTo(MONTANT_MAXIMAL) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Montant de commande trop élevé.");
        }
        CommandePieces commande = new CommandePieces(demande.acheteurId(), Instant.now(), total, null,
                StatutCommande.EN_ATTENTE_PAIEMENT);
        // Chaque quantité est bornée par le stock de son offre, un entier.
        disponibles.stream().sorted(Comparator.comparing(OffrePiece::id))
                .forEach(offre -> commande.ajouterLigne(offre, Math.toIntExact(quantites.get(offre.id()))));
        commandes.saveAndFlush(commande);
        commande.rattacherPaiement(payments.ouvrir(commande.id(), commande.acheteurId(), commande.total()));
        return vue(commande);
    }

    @Transactional
    public CommandeVue commanderPourReparation(UUID repairRequestId, NouvelleCommande demande) {
        var vehicle = providers.repairRequest(repairRequestId);
        for (var ligne : demande.lignes()) {
            var offre = offres.findById(ligne.offreId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, "Offre inconnue."));
            catalogue.compatibiliteVehicule(offre.piece().id(), vehicle.marque(), vehicle.modele(), vehicle.annee());
        }
        return commander(demande);
    }

    /** Acheteur d'une commande, lu par le contrôle d'accès. Absent : null, l'appel répondra 404 ou 403. */
    public Long acheteurDe(long id) {
        return commandes.findById(id).map(CommandePieces::acheteurId).orElse(null);
    }

    /** Lu par l'acheteur, et par MS6 avant de débiter : la commande attend-elle encore son paiement ? */
    public CommandeVue detail(long id) {
        return vue(commandes.findById(id).orElseThrow(CommandePiecesService::introuvable));
    }

    public List<CommandeVue> toutes(StatutCommande statut) {
        var liste = statut == null ? commandes.findAllByOrderByDateCommandeDescIdDesc()
                : commandes.findByStatutOrderByDateCommandeDescIdDesc(statut);
        return liste.stream().map(CommandePiecesService::vue).toList();
    }

    /** Annule une commande non payée et ferme son paiement dans MS6. */
    @Transactional
    public CommandeVue annuler(long id) {
        CommandePieces commande = commandes.trouverPourExpedition(id).orElseThrow(CommandePiecesService::introuvable);
        if (commande.statut() != StatutCommande.EN_ATTENTE_PAIEMENT) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seule une commande en attente de paiement peut être annulée.");
        }
        commande.annuler();
        if (commande.paiementId() != null) {
            payments.cloturer(commande.paiementId());
        }
        return vue(commande);
    }

    /** L'acheteur confirme la réception du colis. */
    @Transactional
    public CommandeVue recevoir(long id) {
        CommandePieces commande = commandes.trouverPourExpedition(id).orElseThrow(CommandePiecesService::introuvable);
        if (commande.statut() != StatutCommande.EXPEDIEE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seule une commande expédiée peut être reçue.");
        }
        commande.livrer();
        return vue(commande);
    }

    @Transactional
    public CommandeVue expedier(long id, DemandeExpedition demande) {
        CommandePieces commande = commandes.trouverPourExpedition(id).orElseThrow(CommandePiecesService::introuvable);
        if (commande.statut() != StatutCommande.PAYEE || commande.paiementId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seule une commande payée peut être expédiée.");
        }
        commande.expedier(demande.transporteur().trim(), demande.numeroSuivi().trim(), demande.livraisonPrevue());
        events.shipped(commande);
        return vue(commande);
    }

    public List<CommandeVue> historique(long acheteurId) {
        return commandes.findByAcheteurIdOrderByDateCommandeDescIdDesc(acheteurId)
                .stream().map(CommandePiecesService::vue).toList();
    }

    private static ResponseStatusException introuvable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable.");
    }

    private static CommandeVue vue(CommandePieces commande) {
        List<LigneVue> lignes = commande.lignes().stream()
                .map(ligne -> new LigneVue(ligne.offre().id(), ligne.quantite(), ligne.prixUnitaire(),
                        ligne.offre().piece().id(), ligne.offre().piece().reference(), ligne.offre().piece().nom()))
                .toList();
        Expedition expedition = commande.expedition();
        ExpeditionVue envoi = expedition == null ? null : new ExpeditionVue(expedition.transporteur(),
                expedition.numeroSuivi(), expedition.dateExpedition(), expedition.livraisonPrevue());
        return new CommandeVue(commande.id(), commande.acheteurId(), commande.dateCommande(), commande.total(),
                commande.paiementId(), commande.statut(), lignes, envoi);
    }
}
