package com.autoworld.spareparts.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.autoworld.spareparts.api.QuoteDtos.DemandeDevis;
import com.autoworld.spareparts.api.QuoteDtos.Devis;
import com.autoworld.spareparts.catalogue.RepairQuoteService;

@RestController
@RequestMapping("/api/parts")
@Tag(name = "Devis MS4")
public class RepairQuoteController {
    private final RepairQuoteService devis;

    public RepairQuoteController(RepairQuoteService devis) {
        this.devis = devis;
    }

    @PostMapping("/repair-quote")
    @Operation(summary = "Calculer le devis de pièces pour une réparation MS3 et une annonce MS1",
            description = "Les besoins et quantités sont fournis par le client. Le devis répartit les quantités entre les offres actives les moins chères, sans réservation de stock.")
    @ApiResponse(responseCode = "200", description = "Devis chiffré")
    @ApiResponse(responseCode = "400", description = "Besoins ou identifiants invalides")
    @ApiResponse(responseCode = "404", description = "Pièce ou ressource fournisseur introuvable")
    @ApiResponse(responseCode = "409", description = "Incompatibilité, réparation terminée ou stock insuffisant")
    @ApiResponse(responseCode = "502", description = "Réponse fournisseur incomplète")
    @ApiResponse(responseCode = "503", description = "Fournisseur indisponible")
    public Devis calculer(@Valid @RequestBody DemandeDevis demande) {
        return devis.calculer(demande);
    }
}
