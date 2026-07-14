package com.eventiq.backend.transport.dto;

import java.time.LocalDate;
import java.util.UUID;

public record TransportBookingResponse(
        UUID id,
        UUID bookingId,
        UUID transportListingId,
        String pickupLocation,
        String dropoffLocation,
        LocalDate tripDate,
        String notes
) {
}
