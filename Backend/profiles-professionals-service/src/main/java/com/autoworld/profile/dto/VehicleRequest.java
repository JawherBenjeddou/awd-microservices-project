package com.autoworld.profile.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record VehicleRequest(
        @NotBlank @Size(max = 20) String immatriculation,
        @Pattern(regexp = "(?i)^$|^[A-HJ-NPR-Z0-9]{17}$", message = "VIN : 17 caractères (sans I, O, Q)") String vin,
        @NotBlank @Size(max = 60) String marque,
        @NotBlank @Size(max = 60) String modele,
        @Min(1950) @Max(2100) Integer annee,
        @PositiveOrZero Integer kilometrage) {
}
