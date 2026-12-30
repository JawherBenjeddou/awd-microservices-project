package com.autoworld.spareparts.catalogue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.autoworld.spareparts.api.QuoteDtos.Allocation;
import com.autoworld.spareparts.api.QuoteDtos.DemandeDevis;
import com.autoworld.spareparts.api.QuoteDtos.Devis;
import com.autoworld.spareparts.api.QuoteDtos.LigneDevis;
import com.autoworld.spareparts.integration.VehicleProviders;

@Service
@Transactional(readOnly = true)
public class RepairQuoteService {
    private static final Set<String> STATUTS_OUVERTS = Set.of("SUBMITTED", "QUOTED", "ACCEPTED", "IN_PROGRESS");
    private static final Set<String> STATUTS_TERMINES = Set.of("COMPLETED", "REJECTED", "CANCELLED");

    private final CatalogueService catalogue;
    private final VehicleProviders providers;

    public RepairQuoteService(CatalogueService catalogue, VehicleProviders providers) {
        this.catalogue = catalogue;
        this.providers = providers;
    }

    public Devis calculer(DemandeDevis demande) {
        var annonce = providers.listing(demande.listingId());
        var reparation = providers.repairContext(demande.repairRequestId());
        var vehicule = reparation.vehicle();
        if (reparation.description() == null || reparation.description().isBlank()
                || reparation.statut() == null
                || (!STATUTS_OUVERTS.contains(reparation.statut()) && !STATUTS_TERMINES.contains(reparation.statut()))) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Demande MS3 incomplète ou statut inconnu.");
        }
        if (STATUTS_TERMINES.contains(reparation.statut())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La demande de réparation est terminée.");
        }
        if (!annonce.marque().equalsIgnoreCase(vehicule.marque())
                || !annonce.modele().equalsIgnoreCase(vehicule.modele())
                || annonce.annee() != vehicule.annee()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "L’annonce et la réparation concernent des véhicules incompatibles.");
        }

        var quantites = new LinkedHashMap<Long, Long>();
        demande.besoins().forEach(besoin -> quantites.merge(besoin.pieceId(), besoin.quantite().longValue(), Long::sum));
        List<LigneDevis> lignes = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (var besoin : quantites.entrySet()) {
            var stock = catalogue.compatibiliteVehicule(besoin.getKey(), vehicule.marque(), vehicule.modele(), vehicule.annee());
            long restant = besoin.getValue();
            if (stock.stockTotal() < restant) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Stock insuffisant pour la pièce " + besoin.getKey() + ".");
            }
            List<Allocation> allocations = new ArrayList<>();
            BigDecimal montant = BigDecimal.ZERO.setScale(2);
            // Le catalogue fournit les offres actives triées par prix puis identifiant.
            for (var offre : stock.offres()) {
                if (restant == 0) break;
                long quantite = Math.min(restant, offre.stock());
                if (quantite == 0) continue;
                BigDecimal sousTotal = offre.prix().multiply(BigDecimal.valueOf(quantite));
                allocations.add(new Allocation(offre.id(), offre.vendeurId(), quantite, offre.prix(), sousTotal));
                montant = montant.add(sousTotal);
                restant -= quantite;
            }
            lignes.add(new LigneDevis(besoin.getKey(), besoin.getValue(), stock.stockTotal(),
                    List.copyOf(allocations), montant));
            total = total.add(montant);
        }
        return new Devis(annonce, vehicule, reparation.description(), reparation.statut(), List.copyOf(lignes), total);
    }
}
