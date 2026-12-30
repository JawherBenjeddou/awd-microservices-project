package com.autoworld.spareparts.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import com.autoworld.spareparts.api.PartDtos.CompatibiliteVehicule;
import com.autoworld.spareparts.api.PartDtos.DetailPiece;
import com.autoworld.spareparts.api.PartDtos.Disponibilite;
import com.autoworld.spareparts.api.PartDtos.NouvelleOffre;
import com.autoworld.spareparts.api.PartDtos.OffreVue;
import com.autoworld.spareparts.api.PartDtos.ResumePiece;
import com.autoworld.spareparts.catalogue.CatalogueService;
import com.autoworld.spareparts.integration.VehicleProviders;

@Tag(name = "Catalogue MS4", description = "Recherche, offres et disponibilité des pièces détachées")
@RestController
@RequestMapping("/api/parts")
public class PartsController {

    private final CatalogueService catalogue;
    private final VehicleProviders vehicleProviders;

    public PartsController(CatalogueService catalogue, VehicleProviders vehicleProviders) {
        this.catalogue = catalogue;
        this.vehicleProviders = vehicleProviders;
    }

    @Operation(summary = "Publier une offre pour une pièce existante",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Utilisez l’identifiant d’une pièce du catalogue et un identifiant vendeur positif. "
                            + "L’exécution ajoute une offre au catalogue.",
                    required = true,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = NouvelleOffre.class),
                            examples = @ExampleObject(name = "Offre pour FLT-001", value = """
                                    {
                                      "pieceId": 1,
                                      "vendeurId": 101,
                                      "etat": "NEUVE",
                                      "prix": 24.90,
                                      "stock": 3
                                    }
                                    """))))
    @ApiResponse(responseCode = "201", description = "Offre créée")
    @ApiResponse(responseCode = "400", description = "Corps invalide ou pièce inconnue",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Catalogue indisponible",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @org.springframework.security.access.prepost.PreAuthorize("@partOwner.allows(authentication, #demande.vendeurId())")
    @PostMapping("/offers")
    public ResponseEntity<OffreVue> offre(@Valid @RequestBody NouvelleOffre demande) {
        OffreVue offre = catalogue.publier(demande);
        return ResponseEntity.created(URI.create("/api/parts/" + offre.pieceId())).body(offre);
    }

    @Operation(summary = "Rechercher des pièces par référence, texte ou véhicule",
            description = "Sans critère, tout le catalogue est renvoyé. La marque et le modèle vont ensemble ; "
                    + "l’année les exige.")
    @ApiResponse(responseCode = "200", description = "Pièces correspondantes")
    @ApiResponse(responseCode = "400", description = "Critères de recherche invalides",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Catalogue indisponible",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/search")
    public List<ResumePiece> recherche(@RequestParam(required = false) String q,
                                       @RequestParam(required = false) String reference,
                                       @RequestParam(required = false) String marque,
                                       @RequestParam(required = false) String modele,
                                       @RequestParam(required = false) @Min(1886) @Max(2200) Integer annee) {
        return catalogue.rechercher(q, reference, marque, modele, annee);
    }

    @Operation(summary = "Consulter une pièce, ses compatibilités et ses offres")
    @ApiResponse(responseCode = "200", description = "Pièce trouvée")
    @ApiResponse(responseCode = "400", description = "Identifiant invalide",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Pièce introuvable",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Catalogue indisponible",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/{id}")
    public DetailPiece detail(@PathVariable long id) {
        return catalogue.detail(id);
    }

    @Operation(summary = "Consulter prix et stock pour le MS3")
    @ApiResponse(responseCode = "200", description = "Disponibilité renvoyée")
    @ApiResponse(responseCode = "400", description = "Identifiant invalide",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Pièce introuvable",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Catalogue indisponible",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/{id}/availability")
    public Disponibilite stock(@PathVariable long id) {
        return catalogue.disponibilite(id);
    }

    @Operation(summary = "Vérifier la compatibilité et le stock pour un véhicule issu du MS1 ou du MS3",
            description = "Renseignez un seul identifiant fournisseur. Les données de démonstration des fournisseurs "
                    + "sont à recréer si leurs bases H2 en mémoire ont été réinitialisées.")
    @ApiResponse(responseCode = "200", description = "Pièce compatible et disponibilité locale")
    @ApiResponse(responseCode = "400", description = "Identifiant invalide ou source ambiguë")
    @ApiResponse(responseCode = "404", description = "Pièce ou ressource fournisseur introuvable")
    @ApiResponse(responseCode = "409", description = "Pièce incompatible")
    @ApiResponse(responseCode = "502", description = "Réponse fournisseur incompatible ou incomplète")
    @ApiResponse(responseCode = "503", description = "Fournisseur indisponible")
    @GetMapping("/{id}/compatibility")
    public CompatibiliteVehicule compatibilite(
            @Parameter(description = "Identifiant de la pièce dans le catalogue MS4.", example = "1")
            @PathVariable long id,
            @Parameter(description = "Identifiant d’une annonce existante dans MS1. Laissez repairRequestId vide.")
            @RequestParam(required = false) Long listingId,
            @Parameter(description = "UUID d’une demande existante dans MS3. Laissez listingId vide.")
            @RequestParam(required = false) UUID repairRequestId) {
        if (id <= 0 || (listingId == null) == (repairRequestId == null) || listingId != null && listingId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Indiquez une pièce et exactement une annonce positive ou une demande de réparation.");
        }
        var vehicule = listingId != null ? vehicleProviders.listing(listingId)
                : vehicleProviders.repairRequest(repairRequestId);
        var disponibilite = catalogue.compatibiliteVehicule(id, vehicule.marque(), vehicule.modele(), vehicule.annee());
        return new CompatibiliteVehicule(vehicule.fournisseur(), vehicule.sourceId(), vehicule.marque(),
                vehicule.modele(), vehicule.annee(), disponibilite);
    }

    @GetMapping("/{id}/repair-compatibility")
    @Operation(summary = "Vérifier la compatibilité et la quantité nécessaire à une réparation MS3")
    public CompatibiliteVehicule compatibiliteReparation(@PathVariable long id,
            @RequestParam UUID repairRequestId, @RequestParam @Min(1) int quantite) {
        var vehicle = vehicleProviders.repairRequest(repairRequestId);
        var stock = catalogue.compatibiliteVehicule(id, vehicle.marque(), vehicle.modele(), vehicle.annee());
        if (stock.stockTotal() < quantite) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock insuffisant pour cette réparation.");
        }
        return new CompatibiliteVehicule(vehicle.fournisseur(), vehicle.sourceId(), vehicle.marque(),
                vehicle.modele(), vehicle.annee(), stock);
    }

    @GetMapping("/{id}/diagnostic")
    @Operation(summary = "Comparer le véhicule de l’annonce MS1 à celui de la réparation MS3")
    public Diagnostic diagnostic(@PathVariable long id, @RequestParam long listingId,
            @RequestParam UUID repairRequestId, @RequestParam(defaultValue = "1") @Min(1) int quantite) {
        if (id <= 0 || listingId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identifiants positifs requis.");
        }
        var vente = vehicleProviders.listing(listingId);
        var reparation = vehicleProviders.repairRequest(repairRequestId);
        if (!vente.marque().equalsIgnoreCase(reparation.marque())
                || !vente.modele().equalsIgnoreCase(reparation.modele())
                || vente.annee() != reparation.annee()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Les deux véhicules ne correspondent pas.");
        }
        var stock = catalogue.compatibiliteVehicule(id, vente.marque(), vente.modele(), vente.annee());
        if (stock.stockTotal() < quantite) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Stock insuffisant pour le diagnostic.");
        }
        return new Diagnostic(vente, reparation, quantite, stock);
    }

    public record Diagnostic(VehicleProviders.Vehicle annonce, VehicleProviders.Vehicle reparation,
                             int quantite, Disponibilite disponibilite) {}
}
