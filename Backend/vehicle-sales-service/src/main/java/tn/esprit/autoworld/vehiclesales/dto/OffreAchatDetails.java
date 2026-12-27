package tn.esprit.autoworld.vehiclesales.dto;

import tn.esprit.autoworld.vehiclesales.client.dto.ProfileDto;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;

/**
 * An offer enriched with data from two places: the listing from this service's database, and
 * the buyer and seller profiles from MS5 (two OpenFeign calls). A profile is null when MS5 no
 * longer knows its id.
 */
public record OffreAchatDetails(OffreAchat offre, AnnonceVente annonce, ProfileDto acheteur, ProfileDto vendeur) {
}
