package com.autoworld.vehiclerental.messaging;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Evenement publie par MS5 (routing key professional.verified) : {proId, type, raisonSociale,
 * statut, verified, ...}. L'agence de MS2 est le profil professionnel "proId" de MS5.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProfessionalVerifiedEvent(@JsonAlias("proId") Long agenceId, boolean verified) {
}
