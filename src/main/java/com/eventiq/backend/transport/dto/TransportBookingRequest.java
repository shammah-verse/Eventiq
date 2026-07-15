package com.eventiq.backend.transport.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record TransportBookingRequest(

        @NotNull(message = "transportListingId is required")
        UUID transportListingId,

        @NotBlank(message = "Pickup location is required")
        String pickupLocation,

        @NotBlank(message = "Dropoff location is required")
        String dropoffLocation,

        @NotNull(message = "Trip date is required")
        @FutureOrPresent(message = "Trip date cannot be in the past")
        LocalDate tripDate,

        @Size(max = 1000)
        String notes
) {
}
