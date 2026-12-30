package com.autoworld.vehiclerental.dto;

import java.time.LocalDate;

public record IndisponibiliteResponse(
		Long id,
		Long vehiculeId,
		LocalDate debut,
		LocalDate fin,
		String motif) {
}