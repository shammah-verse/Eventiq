package com.eventiq.backend.lead.dto;

import jakarta.validation.constraints.Size;

public record DisputeDecisionRequest(

        @Size(max = 1000)
        String resolutionNote
) {
}
