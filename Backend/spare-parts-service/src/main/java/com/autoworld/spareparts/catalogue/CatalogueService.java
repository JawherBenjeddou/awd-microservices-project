package com.autoworld.spareparts.catalogue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.autoworld.spareparts.api.PartDtos.CompatibiliteVue;
import com.autoworld.spareparts.api.PartDtos.DetailPiece;
import com.autoworld.spareparts.api.PartDtos.Disponibilite;
import com.autoworld.spareparts.api.PartDtos.NouvelleOffre;
import com.autoworld.spareparts.api.PartDtos.OffreVue;
import com.autoworld.spareparts.api.PartDtos.ResumePiece;
import com.autoworld.spareparts.api.WorkshopDtos.DemandeDisponibilite;
import com.autoworld.spareparts.api.WorkshopDtos.LigneDisponibilite;
import com.autoworld.spareparts.api.WorkshopDtos.PieceCompatible;
import com.autoworld.spareparts.api.WorkshopDtos.PiecesCompatibles;
import com.autoworld.spareparts.api.WorkshopDtos.ReponseDisponibilite;
import com.autoworld.spareparts.domain.Compatibilite;
import com.autoworld.spareparts.domain.OffrePiece;
import com.autoworld.spareparts.domain.Piece;
import com.autoworld.spareparts.repository.OffrePieceRepository;
import com.autoworld.spareparts.repository.PieceRepository;
import com.autoworld.spareparts.events.ListingRegistry;

@Service
@Transactional(readOnly = true)
public class CatalogueService {

    private final PieceRepository pieces;
    private final OffrePieceRepository offres;
    private final ListingRegistry listings;
    private volatile boolean disponible = true;

    public CatalogueService(PieceRepository pieces, OffrePieceRepository offres, ListingRegistry listings) {
        this.pieces = pieces;
        this.offres = offres;
        this.listings = listings;
    }

    public List<ResumePiece> rechercher(String terme, String reference, String marque, String modele, Integer annee) {
        verifierDisponibilite();
        terme = normaliser(terme);
        reference = normaliser(reference);
        marque = normaliser(marque);
        modele = normaliser(modele);
        // Without any criterion the whole catalogue is returned: the "Pièces" screen opens on it.
        if ((marque == null) != (modele == null) || (annee != null && marque == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Indiquez la marque et le modele ensemble. L’année exige marque et modele.");
        }
        return pieces.rechercher(ouVide(terme), ouVide(reference), ouVide(marque), ouVide(modele),
                        annee == null ? 0 : annee)
                .stream()
                .map(piece -> new ResumePiece(piece.id(), piece.reference(), piece.nom(), piece.categorie(),
                        piece.fabricant(), compatibilites(piece)))
                .toList();
    }

    public DetailPiece detail(long id) {
        verifierDisponibilite();
        Piece piece = trouver(id);
        return new DetailPiece(piece.id(), piece.reference(), piece.nom(), piece.categorie(), piece.fabricant(),
                compatibilites(piece), offresPour(id));
    }

    public Disponibilite disponibilite(long id) {
        verifierDisponibilite();
        trouver(id);
        return stock(id);
    }

    public Disponibilite compatibiliteVehicule(long id, String marque, String modele, int annee) {
        verifierDisponibilite();
        boolean compatible = trouver(id).compatibilites().stream()
                .anyMatch(compatibilite -> compatibilite.couvre(marque, modele, annee));
        if (!compatible) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pièce incompatible avec le véhicule.");
        }
        return stock(id);
    }

    /** Contrat MS3 : pièces montables sur le véhicule, avec le prix le plus bas et le stock total. */
    public PiecesCompatibles compatibles(String marque, String modele, Integer annee) {
        verifierDisponibilite();
        marque = normaliser(marque);
        if (marque == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La marque du véhicule est requise.");
        }
        modele = normaliser(modele);
        return new PiecesCompatibles(pieces
                .compatibles(marque, modele == null ? Compatibilite.TOUS : modele, annee == null ? 0 : annee)
                .stream().map(piece -> {
                    Disponibilite stock = stock(piece.id());
                    return new PieceCompatible(piece.id(), piece.nom(), prixCatalogue(stock), stock.stockTotal());
                }).toList());
    }

    /**
     * Contrat MS3 : stock et prix des pièces d'un devis. Chaque quantité est servie par les offres
     * actives les moins chères, sans réservation de stock.
     */
    public ReponseDisponibilite disponibilites(DemandeDisponibilite demande) {
        verifierDisponibilite();
        var vues = new HashSet<Long>();
        List<LigneDisponibilite> lignes = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (var besoin : demande.items()) {
            if (!vues.add(besoin.partId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La pièce " + besoin.partId() + " figure deux fois dans la demande.");
            }
            Piece piece = trouver(besoin.partId());
            Disponibilite stock = stock(piece.id());
            boolean disponible = stock.stockTotal() >= besoin.quantity();
            BigDecimal montant = BigDecimal.ZERO.setScale(2);
            long restant = disponible ? besoin.quantity() : 0;
            for (OffreVue offre : stock.offres()) {
                long quantite = Math.min(restant, offre.stock());
                montant = montant.add(offre.prix().multiply(BigDecimal.valueOf(quantite)));
                restant -= quantite;
            }
            lignes.add(new LigneDisponibilite(piece.id(), piece.nom(), prixCatalogue(stock), besoin.quantity(),
                    stock.stockTotal(), montant, disponible));
            total = total.add(montant);
        }
        return new ReponseDisponibilite(List.copyOf(lignes), lignes.stream().allMatch(LigneDisponibilite::available),
                total);
    }

    /** Prix de l'offre en stock la moins chère ; à défaut, de l'offre la moins chère. */
    private static BigDecimal prixCatalogue(Disponibilite stock) {
        return stock.prixMinimum() != null ? stock.prixMinimum()
                : stock.offres().stream().map(OffreVue::prix).findFirst().orElse(null);
    }

    private Disponibilite stock(long id) {
        List<OffreVue> liste = offresPour(id);
        return new Disponibilite(id, liste.stream().mapToLong(OffreVue::stock).sum(),
                liste.stream().filter(offre -> offre.stock() > 0).map(OffreVue::prix).findFirst().orElse(null), liste);
    }

    @Transactional
    public OffreVue publier(NouvelleOffre demande) {
        verifierDisponibilite();
        Piece piece = pieces.findById(demande.pieceId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "La pièce de l’offre est inconnue."));
        if (demande.listingId() != null && listings.lock(demande.listingId()).removed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "L’annonce associée a été retirée.");
        }
        OffrePiece offre = new OffrePiece(piece, demande.vendeurId(), demande.etat(), demande.prix(), demande.stock());
        offre.associerAnnonce(demande.listingId());
        return offreVue(offres.save(offre));
    }

    long verifierCatalogue() {
        verifierDisponibilite();
        return pieces.count();
    }

    void setDisponible(boolean disponible) {
        this.disponible = disponible;
    }

    private void verifierDisponibilite() {
        if (!disponible) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Indisponibilité simulée du catalogue.");
        }
    }

    private Piece trouver(long id) {
        return pieces.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Pièce introuvable."));
    }

    private List<OffreVue> offresPour(long id) {
        return offres.findByPiece_IdOrderByPrixAscIdAsc(id).stream().filter(OffrePiece::active)
                .map(CatalogueService::offreVue).toList();
    }

    private static OffreVue offreVue(OffrePiece offre) {
        return new OffreVue(offre.id(), offre.piece().id(), offre.vendeurId(), offre.etat(), offre.prix(), offre.stock());
    }

    private static List<CompatibiliteVue> compatibilites(Piece piece) {
        return piece.compatibilites().stream()
                .map(c -> new CompatibiliteVue(c.marque(), c.modele(), c.anneeDebut(), c.anneeFin()))
                .toList();
    }

    private static String normaliser(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.trim();
    }

    private static String ouVide(String valeur) {
        return valeur == null ? "" : valeur;
    }
}
