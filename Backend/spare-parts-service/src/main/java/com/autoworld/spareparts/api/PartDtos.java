package com.autoworld.spareparts.api;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.List;
import com.autoworld.spareparts.domain.CategoriePiece;
import com.autoworld.spareparts.domain.EtatPiece;

public final class PartDtos {

    private PartDtos() {
    }

    public record NouvelleOffre(
            @NotNull @Positive Long pieceId,
            @NotNull @Positive Long vendeurId,
            @NotNull EtatPiece etat,
            @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal prix,
            @NotNull @PositiveOrZero Integer stock,
            @Positive Long listingId) {
        public NouvelleOffre(Long pieceId, Long vendeurId, EtatPiece etat, BigDecimal prix, Integer stock) {
            this(pieceId, vendeurId, etat, prix, stock, null);
        }
    }

    public record CompatibiliteVue(String marque, String modele, int anneeDebut, int anneeFin) {}

    public record ResumePiece(long id, String reference, String nom, CategoriePiece categorie,
                              String fabricant, List<CompatibiliteVue> compatibilites) {}

    public record OffreVue(long id, long pieceId, long vendeurId, EtatPiece etat, BigDecimal prix, int stock) {}

    public record DetailPiece(long id, String reference, String nom, CategoriePiece categorie,
                              String fabricant, List<CompatibiliteVue> compatibilites, List<OffreVue> offres) {}

    public record Disponibilite(long pieceId, long stockTotal, BigDecimal prixMinimum, List<OffreVue> offres) {}

    public record CompatibiliteVehicule(String fournisseur, String sourceId, String marque, String modele,
                                        int annee, Disponibilite disponibilite) {}
}
