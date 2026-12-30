package com.autoworld.profile.dto;

/** User profile as read by the other services (MS1: seller / buyer of a listing). */
public record PublicProfileResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String city) {
}
