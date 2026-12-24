package tn.esprit.autoworld.vehiclesales.controller;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import lombok.RequiredArgsConstructor;
import tn.esprit.autoworld.vehiclesales.config.BuyerProfile;
import tn.esprit.autoworld.vehiclesales.entity.*;
import tn.esprit.autoworld.vehiclesales.repository.*;
import tn.esprit.autoworld.vehiclesales.service.*;

@RestController
@RequestMapping("/api/listings")
@RequiredArgsConstructor
@Transactional
public class CatalogueController {
    private final AnnonceVenteService listings;
    private final FavoriRepository favorites;
    private final PhotoVehiculeRepository photos;

    public record Image(@NotBlank @Size(max=500) @org.hibernate.validator.constraints.URL(protocol="https") String url) {}

    @PostMapping("/{id}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    public PhotoVehicule photo(@PathVariable Long id, @Valid @RequestBody Image image) {
        var listing = listings.lock(id);
        BuyerProfile.check(listing.getVendeurId());
        int number = listing.getPhotos().size() + 1;
        return photos.save(PhotoVehicule.builder().annonce(listing).url(image.url())
                .ordre(number).principale(number == 1).build());
    }

    @PostMapping("/compare")
    public List<AnnonceVente> compare(@RequestBody List<Long> ids) {
        if (ids.size() < 2 || ids.size() > 3 || ids.contains(null) || ids.stream().distinct().count() != ids.size())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisissez deux ou trois annonces distinctes");
        return ids.stream().map(listings::findById).toList();
    }

    @GetMapping("/favorites")
    public List<Long> favorites() {
        return favorites.findByUserId(BuyerProfile.id()).stream().map(f -> f.getAnnonce().getId()).toList();
    }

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
