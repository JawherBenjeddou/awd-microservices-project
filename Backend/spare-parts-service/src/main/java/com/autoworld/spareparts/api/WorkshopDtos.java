package com.autoworld.spareparts.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Contrat lu par MS3 (repair-maintenance-service) pour chiffrer les pièces d'un devis. Les noms
 * des champs sont ceux de son client OpenFeign {@code SparePartsClient}.
 */
public final class WorkshopDtos {

    private WorkshopDtos() {
    }

    public record PieceCompatible(long partId, String name, BigDecimal price, long stock) {}

    public record PiecesCompatibles(List<PieceCompatible> items) {}

    public record Besoin(@NotNull @Positive Long partId, @NotNull @Positive Integer quantity) {}

    public record DemandeDisponibilite(@NotNull @Size(min = 1, max = 100) List<@NotNull @Valid Besoin> items) {}

    public record LigneDisponibilite(long partId, String name, BigDecimal unitPrice, int quantity, long stock,
                                     BigDecimal lineTotal, boolean available) {}

    public record ReponseDisponibilite(List<LigneDisponibilite> lines, boolean allAvailable, BigDecimal total) {}
}
