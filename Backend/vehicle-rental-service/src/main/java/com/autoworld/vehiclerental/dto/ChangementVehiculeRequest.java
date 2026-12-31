package com.autoworld.vehiclerental.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ChangementVehiculeRequest(@NotNull @Positive Long vehiculeId) {
}
