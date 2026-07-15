package com.eventiq.backend.booking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        UUID leadUnlockId,
        String status,
        BigDecimal bookingFeeAmount,
        Instant confirmedAt,
        Instant cancelledAt,
        String cancellationReason
) {
}
