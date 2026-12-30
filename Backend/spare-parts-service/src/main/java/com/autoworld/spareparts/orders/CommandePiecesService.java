package com.autoworld.spareparts.orders;

import java.math.BigDecimal;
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

    public CommandePiecesService(CommandePiecesRepository commandes, OffrePieceRepository offres,
            PartsEvents events, CatalogueService catalogue, VehicleProviders providers) {
        this.commandes = commandes;
        this.offres = offres;
        this.events = events;
        this.catalogue = catalogue;
        this.providers = providers;
    }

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
        // Le contrat MS6 manque. La validation est en lecture seule et ne réserve aucun stock.
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "L’initiation du paiement MS6 est indisponible dans cette validation.");
    }

    public CommandeVue commanderPourReparation(UUID repairRequestId, NouvelleCommande demande) {
        var vehicle = providers.repairRequest(repairRequestId);
        for (var ligne : demande.lignes()) {
            var offre = offres.findById(ligne.offreId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, "Offre inconnue."));
            catalogue.compatibiliteVehicule(offre.piece().id(), vehicle.marque(), vehicle.modele(), vehicle.annee());
        }
        return commander(demande);
    }

    @Transactional
    public CommandeVue expedier(long id, DemandeExpedition demande) {
        CommandePieces commande = commandes.trouverPourExpedition(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Commande introuvable."));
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

    private static CommandeVue vue(CommandePieces commande) {
        List<LigneVue> lignes = commande.lignes().stream()
                .map(ligne -> new LigneVue(ligne.offre().id(), ligne.quantite(), ligne.prixUnitaire()))
                .toList();
        Expedition expedition = commande.expedition();
        ExpeditionVue envoi = expedition == null ? null : new ExpeditionVue(expedition.transporteur(),
                expedition.numeroSuivi(), expedition.dateExpedition(), expedition.livraisonPrevue());
        return new CommandeVue(commande.id(), commande.acheteurId(), commande.dateCommande(), commande.total(),
                commande.paiementId(), commande.statut(), lignes, envoi);
    }
}
