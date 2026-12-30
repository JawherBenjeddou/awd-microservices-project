package com.autoworld.spareparts.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.autoworld.spareparts.api.OrderDtos.CommandeVue;
import com.autoworld.spareparts.api.OrderDtos.DemandeExpedition;
import com.autoworld.spareparts.api.OrderDtos.NouvelleCommande;
import com.autoworld.spareparts.orders.CommandePiecesService;

@Tag(name = "Commandes MS4", description = "Commande, expédition et historique des pièces")
@RestController
@RequestMapping("/api/parts-orders")
public class PartsOrdersController {

    private final CommandePiecesService commandes;

    public PartsOrdersController(CommandePiecesService commandes) {
        this.commandes = commandes;
    }

    @Operation(summary = "Valider une demande de commande avant le paiement MS6")
    @ApiResponse(responseCode = "400", description = "Données, offre ou montant invalides",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Stock insuffisant",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Paiement MS6 indisponible. Aucune écriture réalisée.",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @org.springframework.security.access.prepost.PreAuthorize("@partOwner.allows(authentication, #demande.acheteurId())")
    @PostMapping
    public CommandeVue commander(@Valid @RequestBody NouvelleCommande demande) {
        return commandes.commander(demande);
    }

    @org.springframework.security.access.prepost.PreAuthorize("@partOwner.allows(authentication, #demande.acheteurId())")
    @PostMapping("/repair/{repairRequestId}")
    @Operation(summary = "Valider les pièces compatibles avec la réparation avant paiement MS6")
    @ApiResponse(responseCode = "503", description = "Contrat paiement MS6 indisponible")
    public CommandeVue commanderPourReparation(@PathVariable UUID repairRequestId,
            @Valid @RequestBody NouvelleCommande demande) {
        return commandes.commanderPourReparation(repairRequestId, demande);
    }

    @Operation(summary = "Enregistrer l’expédition d’une commande payée")
    @ApiResponse(responseCode = "200", description = "Expédition enregistrée")
    @ApiResponse(responseCode = "400", description = "Identifiant ou données de suivi invalides",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Commande introuvable",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Commande non payée ou déjà expédiée",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PutMapping("/{id}/ship")
    public CommandeVue expedier(@PathVariable long id, @Valid @RequestBody DemandeExpedition demande) {
        return commandes.expedier(id, demande);
    }

    @Operation(summary = "Lister les commandes d’un acheteur")
    @ApiResponse(responseCode = "200", description = "Historique renvoyé")
    @ApiResponse(responseCode = "400", description = "Identifiant acheteur absent ou invalide",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @org.springframework.security.access.prepost.PreAuthorize("@partOwner.allows(authentication, #acheteurId)")
    @GetMapping("/history")
    public List<CommandeVue> historique(@RequestParam @Positive long acheteurId) {
        return commandes.historique(acheteurId);
    }
}
