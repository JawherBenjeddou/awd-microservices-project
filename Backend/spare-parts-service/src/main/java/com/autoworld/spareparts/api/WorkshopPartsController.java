package com.autoworld.spareparts.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.autoworld.spareparts.api.WorkshopDtos.DemandeDisponibilite;
import com.autoworld.spareparts.api.WorkshopDtos.PiecesCompatibles;
import com.autoworld.spareparts.api.WorkshopDtos.ReponseDisponibilite;
import com.autoworld.spareparts.catalogue.CatalogueService;

/**
 * Appels synchrones de MS3 : le garage qui établit un devis demande les pièces montables sur le
 * véhicule, puis leur prix et leur stock. Le jeton du garagiste est propagé par OpenFeign.
 */
@Tag(name = "Atelier MS3", description = "Pièces compatibles, prix et stock pour le devis d’une réparation")
@RestController
@RequestMapping("/api/parts")
public class WorkshopPartsController {

    private final CatalogueService catalogue;

    public WorkshopPartsController(CatalogueService catalogue) {
        this.catalogue = catalogue;
    }

    @Operation(summary = "Lister les pièces compatibles avec un véhicule (appelé par MS3)",
            description = "Les consommables universels sont toujours renvoyés. Le prix est celui de l’offre en "
                    + "stock la moins chère et le stock additionne les offres actives.")
    @ApiResponse(responseCode = "200", description = "Pièces compatibles")
    @ApiResponse(responseCode = "400", description = "Marque absente ou année invalide",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/compatible")
    public PiecesCompatibles compatibles(
            @Parameter(example = "BMW") @RequestParam String marque,
            @Parameter(example = "M3") @RequestParam(required = false) String modele,
            @Parameter(example = "2018") @RequestParam(required = false) @Min(1886) @Max(2200) Integer annee) {
        return catalogue.compatibles(marque, modele, annee);
    }

    @Operation(summary = "Chiffrer les pièces d’un devis et vérifier leur stock (appelé par MS3)",
            description = "Aucun stock n’est réservé : la quantité est servie par les offres les moins chères.")
    @ApiResponse(responseCode = "200", description = "Prix et stock de chaque pièce demandée")
    @ApiResponse(responseCode = "400", description = "Liste vide, quantité invalide ou pièce en double",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Pièce introuvable",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/availability")
    public ReponseDisponibilite disponibilites(@Valid @RequestBody DemandeDisponibilite demande) {
        return catalogue.disponibilites(demande);
    }
}
