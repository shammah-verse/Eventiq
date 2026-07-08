package com.eventiq.backend.availability.dto;

import java.time.LocalDate;
import java.util.UUID;

public record BlockedDateResponse(
        UUID id,
        LocalDate date,
        String reason
) {
}
