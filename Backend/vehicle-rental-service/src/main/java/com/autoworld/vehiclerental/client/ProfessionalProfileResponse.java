package com.autoworld.vehiclerental.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Reponse de MS5 : GET /api/pros/{id}. MS5 renvoie aussi adresse, telephone, email, statut et active :
 * ces champs sont ignores ici pour que MS2 reste tolerant aux evolutions du contrat.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProfessionalProfileResponse(Long id, String nom, String ville, Boolean verified) {
}
