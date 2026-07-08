package com.eventiq.backend.user.dto;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Public-facing user representation. Deliberately excludes passwordHash —
 * MapStruct is configured to never map it (see UserMapper); it does not
 * merely "happen" to be absent from this record.
 */
public record UserResponse(
        UUID id,
        String email,
        String phone,
        String status,
        Set<String> roles,
        Instant createdAt
) {
}
