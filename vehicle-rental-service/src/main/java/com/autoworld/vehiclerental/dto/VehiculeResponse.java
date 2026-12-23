package com.autoworld.vehiclerental.dto;

import com.autoworld.vehiclerental.entity.CategorieLocation;

public record VehiculeResponse(Long id, Long agenceId, String marque, String modele, int annee,
		CategorieLocation categorie, int nbPlaces, String ville, boolean actif, TarifResponse tarif) {
}
