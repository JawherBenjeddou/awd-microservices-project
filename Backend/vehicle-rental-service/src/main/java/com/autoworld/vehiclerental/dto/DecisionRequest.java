package com.autoworld.vehiclerental.dto;

import com.autoworld.vehiclerental.service.DecisionReservation;

import jakarta.validation.constraints.NotNull;

public record DecisionRequest(@NotNull DecisionReservation decision) {
}
