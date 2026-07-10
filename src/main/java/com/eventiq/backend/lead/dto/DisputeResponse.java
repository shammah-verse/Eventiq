package com.eventiq.backend.lead.dto;

import java.time.Instant;
import java.util.UUID;

public record DisputeResponse(
        UUID id,
        UUID leadUnlockId,
        String reasonCode,
        String evidenceNotes,
        String status,
        String resolutionNote,
        Instant createdAt,
        Instant resolvedAt
) {
}
