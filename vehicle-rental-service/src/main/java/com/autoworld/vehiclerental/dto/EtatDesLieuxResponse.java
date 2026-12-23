package com.autoworld.vehiclerental.dto;

import com.autoworld.vehiclerental.entity.TypeEtat;

public record EtatDesLieuxResponse(Long id, Long reservationId, TypeEtat type, int kilometrage,
		int niveauCarburant, String dommages, String photosUrl) {
}
