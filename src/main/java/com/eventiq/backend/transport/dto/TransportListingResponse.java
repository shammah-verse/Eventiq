package com.eventiq.backend.transport.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record TransportListingResponse(
        UUID id,
        String vehicleType,
        int capacity,
        BigDecimal flatRate,
        BigDecimal ratePerKm,
        boolean active
) {
}
