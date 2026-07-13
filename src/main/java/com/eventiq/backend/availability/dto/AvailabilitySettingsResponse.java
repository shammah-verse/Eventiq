package com.eventiq.backend.availability.dto;

import java.util.Map;
import java.util.UUID;

public record AvailabilitySettingsResponse(
        UUID vendorId,
        Map<String, String> workingHours,
        int maxDailyBookings,
        boolean autoAccept
) {
}
