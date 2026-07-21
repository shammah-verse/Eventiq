package com.eventiq.backend.admin.dto;

import java.util.UUID;

public record UserSummaryResponse(
        UUID id,
        String email,
        String status
) {
}
