package com.eventiq.backend.matching.dto;

import com.eventiq.backend.event.dto.EventResponse;
import java.util.UUID;

public record MatchedLeadResult(
        UUID leadId,
        EventResponse event,
        double distanceKm,
        boolean availableOnDate
) {
}
