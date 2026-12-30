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
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.autoworld.spareparts.api.OrderDtos.CommandeVue;
import com.autoworld.spareparts.api.OrderDtos.DemandeExpedition;
import com.autoworld.spareparts.api.OrderDtos.NouvelleCommande;
import com.autoworld.spareparts.domain.StatutCommande;
import com.autoworld.spareparts.orders.CommandePiecesService;

@Tag(name = "Commandes MS4", description = "Commande, expédition et historique des pièces")
@RestController
@RequestMapping("/api/parts-orders")
public class PartsOrdersController {

    private final CommandePiecesService commandes;

    public PartsOrdersController(CommandePiecesService commandes) {
        this.commandes = commandes;
    }

    @Operation(summary = "Passer une commande et ouvrir son paiement dans MS6",
            description = "La commande est enregistrée en attente de paiement et MS6 ouvre le paiement (OpenFeign). "
                    + "Le client le règle avec POST /api/payments/{paiementId}/pay ; MS6 publie alors "
                    + "PaymentCompleted, que MS4 consomme pour retirer le stock et passer la commande à PAYEE.")
    @ApiResponse(responseCode = "201", description = "Commande en attente de paiement, avec son paiementId")
    @ApiResponse(responseCode = "400", description = "Données, offre ou montant invalides",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Stock insuffisant",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Paiement MS6 indisponible. Aucune écriture réalisée.",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PreAuthorize("@partOwner.allows(authentication, #demande.acheteurId())")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public CommandeVue commander(@Valid @RequestBody NouvelleCommande demande) {
        return commandes.commander(demande);
    }

    @PreAuthorize("@partOwner.allows(authentication, #demande.acheteurId())")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/repair/{repairRequestId}")
    @Operation(summary = "Commander les pièces d’une réparation MS3 après contrôle de compatibilité",
            description = "MS4 lit le véhicule de la demande dans MS3 (OpenFeign) : une pièce incompatible est refusée.")
    @ApiResponse(responseCode = "201", description = "Commande en attente de paiement")
    @ApiResponse(responseCode = "409", description = "Pièce incompatible ou stock insuffisant")
    @ApiResponse(responseCode = "503", description = "MS3 ou paiement MS6 indisponible. Aucune écriture réalisée.")
    public CommandeVue commanderPourReparation(@PathVariable UUID repairRequestId,
            @Valid @RequestBody NouvelleCommande demande) {
        return commandes.commanderPourReparation(repairRequestId, demande);
    }

    @Operation(summary = "Lister toutes les commandes, pour préparer les expéditions (ADMIN)")
    @ApiResponse(responseCode = "200", description = "Commandes, les plus récentes d’abord")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public List<CommandeVue> toutes(@RequestParam(required = false) StatutCommande statut) {
        return commandes.toutes(statut);
    }

    @Operation(summary = "Consulter une commande",
            description = "Réservé à l’acheteur et à l’administrateur. MS6 l’appelle avec le jeton du client avant "
                    + "de débiter : la commande doit encore attendre son paiement.")
    @ApiResponse(responseCode = "200", description = "Commande trouvée")
    @ApiResponse(responseCode = "403", description = "Commande d’un autre acheteur",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Commande introuvable",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PreAuthorize("@partOwner.allows(authentication, @commandePiecesService.acheteurDe(#id))")
    @GetMapping("/{id}")
    public CommandeVue detail(@PathVariable long id) {
        return commandes.detail(id);
    }

    @Operation(summary = "Annuler une commande non payée",
            description = "Le paiement ouvert dans MS6 est fermé par le même appel (OpenFeign).")
    @ApiResponse(responseCode = "200", description = "Commande annulée")
    @ApiResponse(responseCode = "404", description = "Commande introuvable",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Commande déjà payée, expédiée ou annulée",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Paiement MS6 indisponible. Commande inchangée.",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PreAuthorize("@partOwner.allows(authentication, @commandePiecesService.acheteurDe(#id))")
    @PutMapping("/{id}/cancel")
    public CommandeVue annuler(@PathVariable long id) {
        return commandes.annuler(id);
    }

    @Operation(summary = "Confirmer la réception d’une commande expédiée")
    @ApiResponse(responseCode = "200", description = "Commande livrée")
    @ApiResponse(responseCode = "404", description = "Commande introuvable",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Commande non expédiée",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PreAuthorize("@partOwner.allows(authentication, @commandePiecesService.acheteurDe(#id))")
    @PutMapping("/{id}/deliver")
    public CommandeVue recevoir(@PathVariable long id) {
        return commandes.recevoir(id);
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
    @PreAuthorize("@partOwner.allows(authentication, #acheteurId)")
    @GetMapping("/history")
    public List<CommandeVue> historique(@RequestParam @Positive long acheteurId) {
        return commandes.historique(acheteurId);
    }
}
