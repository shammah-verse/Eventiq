package com.eventiq.backend.availability.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record AvailabilitySettingsRequest(

        @NotNull(message = "Working hours are required (use an empty map for no set schedule)")
        Map<String, String> workingHours,

        @Min(value = 0, message = "Max daily bookings cannot be negative")
        int maxDailyBookings,

        boolean autoAccept
) {
}
