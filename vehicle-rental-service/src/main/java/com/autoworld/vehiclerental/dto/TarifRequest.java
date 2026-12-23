package com.autoworld.vehiclerental.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record TarifRequest(
		@NotNull @DecimalMin(value = "0.01") BigDecimal prixJour,
		@NotNull @DecimalMin(value = "0.01") BigDecimal prixSemaine,
		@NotNull @DecimalMin(value = "0.00") BigDecimal caution,
		@Min(0) int kmInclusParJour) {
}
