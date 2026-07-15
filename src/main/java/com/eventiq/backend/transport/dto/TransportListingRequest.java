package com.eventiq.backend.transport.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public record TransportListingRequest(

        @NotBlank(message = "Vehicle type is required")
        String vehicleType,

        @Min(value = 1, message = "Capacity must be at least 1")
        int capacity,

        @DecimalMin(value = "0", message = "Flat rate cannot be negative")
        BigDecimal flatRate,

        @DecimalMin(value = "0", message = "Rate per km cannot be negative")
        BigDecimal ratePerKm
) {
}
