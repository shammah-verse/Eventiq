package com.eventiq.backend.event.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * The masking-aware event representation. {@code hostPhone} and
 * {@code hostEmail} are null unless the mapper determines the caller is
 * authorized to see them (currently: the referrer who submitted it; from
 * Phase 3 onward, also the vendor who unlocked the lead) — see
 * Section 6 and EventMapper.
 */
public record EventResponse(
        UUID id,
        String eventTypeName,
        String hostName,
        String hostPhone,
        String hostEmail,
        String county,
        BigDecimal budgetMin,
        BigDecimal budgetMax,
        LocalDate eventDate,
        Set<String> servicesNeeded,
        String notes,
        String status,
        Instant createdAt
) {
}
