package com.autoworld.vehiclerental.dto;

import java.math.BigDecimal;

public record TarifResponse(BigDecimal prixJour, BigDecimal prixSemaine, BigDecimal caution,
		int kmInclusParJour) {
}
