package tn.esprit.autoworld.vehiclesales.controller;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import tn.esprit.autoworld.vehiclesales.config.BuyerProfile;
import tn.esprit.autoworld.vehiclesales.entity.*;
import tn.esprit.autoworld.vehiclesales.repository.*;
import tn.esprit.autoworld.vehiclesales.service.*;

@RestController
@RequestMapping("/api/listings")
@RequiredArgsConstructor
@Transactional
@Tag(name = "Catalogue", description = "Photos, favourites and comparison of listings")
public class CatalogueController {
    private final AnnonceVenteService listings;
    private final FavoriRepository favorites;
    private final PhotoVehiculeRepository photos;

    public record Image(@NotBlank @Size(max=500) @org.hibernate.validator.constraints.URL(protocol="https") String url) {}

    @Operation(summary = "Add a photo to a listing",
            description = "Reserved to the seller. The first photo becomes the cover of the listing.")
    @ApiResponse(responseCode = "201", description = "Photo added")
    @ApiResponse(responseCode = "400", description = "The URL is missing, too long or not HTTPS")
    @ApiResponse(responseCode = "403", description = "The caller is not the seller")
    @ApiResponse(responseCode = "404", description = "Listing not found")
    @PostMapping("/{id}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    public PhotoVehicule photo(@PathVariable Long id, @Valid @RequestBody Image image) {
        var listing = listings.lock(id);
        BuyerProfile.check(listing.getVendeurId());
        int number = listing.getPhotos().size() + 1;
        return photos.save(PhotoVehicule.builder().annonce(listing).url(image.url())
                .ordre(number).principale(number == 1).build());
    }

    @Operation(summary = "Compare two or three listings",
            description = "Body: the ids of the listings. They come back in the same order.")
    @ApiResponse(responseCode = "200", description = "The listings to put side by side")
    @ApiResponse(responseCode = "400", description = "Fewer than two ids, more than three, or the same id twice")
    @ApiResponse(responseCode = "404", description = "One of the listings does not exist")
    @PostMapping("/compare")
    public List<AnnonceVente> compare(@RequestBody List<Long> ids) {
        if (ids.size() < 2 || ids.size() > 3 || ids.contains(null) || ids.stream().distinct().count() != ids.size())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisissez deux ou trois annonces distinctes");
        return ids.stream().map(listings::findById).toList();
    }

    @Operation(summary = "List my favourite listings",
            description = "Ids of the listings saved by the caller, identified by the profile of the token.")
    @GetMapping("/favorites")
    public List<Long> favorites() {
        return favorites.findByUserId(BuyerProfile.id()).stream().map(f -> f.getAnnonce().getId()).toList();
    }

    @Operation(summary = "Add a listing to my favourites, or remove it",
            description = "enabled=true saves the listing, enabled=false removes it. Returns the ids of my favourites.")
    @ApiResponse(responseCode = "200", description = "My favourites after the change")
    @ApiResponse(responseCode = "404", description = "Listing not found")
    @PutMapping("/{id}/favorite")
    public List<Long> favorite(@PathVariable Long id, @RequestParam boolean enabled) {
        var listing = listings.lock(id);
        Long user = BuyerProfile.id();
        var favorite = favorites.findByUserIdAndAnnonceId(user, id);
        if (enabled && favorite.isEmpty()) favorites.save(Favori.builder().annonce(listing).userId(user).build());
        if (!enabled) favorite.ifPresent(favorites::delete);
        return favorites();
    }
}
