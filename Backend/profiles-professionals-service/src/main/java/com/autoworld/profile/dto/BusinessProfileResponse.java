package com.autoworld.profile.dto;

import java.util.UUID;

/**
 * Business card shared with the other services (MS3 checks the garage of an appointment with it).
 * id = public id of the pro; status = ACTIVE (verified), PENDING, REJECTED or SUSPENDED.
 */
public record BusinessProfileResponse(
        UUID id,
        String name,
        String type,
        String status,
        boolean verified,
        String city) {
}
