package com.autoworld.vehiclerental.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record IndisponibiliteRequest(
		@NotNull LocalDate debut,
		@NotNull LocalDate fin,
		@NotBlank String motif) {
}