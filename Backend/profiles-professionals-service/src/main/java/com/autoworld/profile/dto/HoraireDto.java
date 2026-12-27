package com.autoworld.profile.dto;

import java.time.DayOfWeek;
import java.time.LocalTime;

import jakarta.validation.constraints.NotNull;

public record HoraireDto(
        @NotNull DayOfWeek jour,
        @NotNull LocalTime ouverture,
        @NotNull LocalTime fermeture) {
}
