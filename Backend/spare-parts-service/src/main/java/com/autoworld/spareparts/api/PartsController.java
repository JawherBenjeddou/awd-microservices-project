package com.autoworld.spareparts.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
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

    @Operation(summary = "Publier une offre pour une pièce existante")
    @ApiResponse(responseCode = "201", description = "Offre créée")
    @ApiResponse(responseCode = "400", description = "Corps invalide ou pièce inconnue",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Catalogue indisponible",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/offers")
    public ResponseEntity<OffreVue> offre(@Valid @RequestBody NouvelleOffre demande) {
        OffreVue offre = catalogue.publier(demande);
        return ResponseEntity.created(URI.create("/api/parts/" + offre.pieceId())).body(offre);
    }

    @Operation(summary = "Rechercher des pièces par référence, texte ou véhicule")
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

    @Operation(summary = "Vérifier la compatibilité et le stock pour un véhicule issu du MS1 ou du MS3")
    @ApiResponse(responseCode = "200", description = "Pièce compatible et disponibilité locale")
    @ApiResponse(responseCode = "400", description = "Identifiant invalide ou source ambiguë")
    @ApiResponse(responseCode = "404", description = "Pièce ou ressource fournisseur introuvable")
    @ApiResponse(responseCode = "409", description = "Pièce incompatible")
    @ApiResponse(responseCode = "502", description = "Réponse fournisseur incompatible ou incomplète")
    @ApiResponse(responseCode = "503", description = "Fournisseur indisponible")
    @GetMapping("/{id}/compatibility")
    public CompatibiliteVehicule compatibilite(@PathVariable long id,
                                               @RequestParam(required = false) Long listingId,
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
}
