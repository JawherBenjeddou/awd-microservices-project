package com.autoworld.spareparts.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import com.autoworld.spareparts.integration.VehicleProviders.Vehicle;

public final class QuoteDtos {
    private QuoteDtos() {}

    public record DemandeDevis(@NotNull @Positive Long listingId,
                               @NotNull UUID repairRequestId,
                               @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid Besoin> besoins) {}

    public record Besoin(@NotNull @Positive Long pieceId, @NotNull @Positive Integer quantite) {}

    public record Allocation(long offreId, long vendeurId, long quantite,
                             BigDecimal prixUnitaire, BigDecimal sousTotal) {}

    public record LigneDevis(long pieceId, long quantite, long stockDisponible,
                             List<Allocation> offres, BigDecimal montant) {}

    public record Devis(Vehicle annonce, Vehicle reparation, String descriptionReparation,
                        String statutReparation, List<LigneDevis> lignes, BigDecimal montantTotal) {}
}
