package com.autoworld.spareparts.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import com.autoworld.spareparts.domain.StatutCommande;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record NouvelleCommande(
            @NotNull @Positive Long acheteurId,
            @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid NouvelleLigne> lignes) {}

    public record NouvelleLigne(@NotNull @Positive Long offreId, @NotNull @Positive Integer quantite) {}

    public record DemandeExpedition(
            @NotBlank @Size(max = 100) String transporteur,
            @NotBlank @Size(max = 100) String numeroSuivi,
            @NotNull @FutureOrPresent LocalDate livraisonPrevue) {}

    public record LigneVue(long offreId, int quantite, BigDecimal prixUnitaire, long pieceId, String reference,
                           String nom) {}

    public record ExpeditionVue(String transporteur, String numeroSuivi, Instant dateExpedition,
                                LocalDate livraisonPrevue) {}

    public record CommandeVue(long id, long acheteurId, Instant dateCommande, BigDecimal total,
                              Long paiementId, StatutCommande statut, List<LigneVue> lignes,
                              ExpeditionVue expedition) {}
}
