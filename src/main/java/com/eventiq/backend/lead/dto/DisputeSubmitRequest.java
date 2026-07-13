package com.eventiq.backend.lead.dto;

import com.eventiq.backend.lead.entity.DisputeReasonCode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DisputeSubmitRequest(

        @NotNull(message = "reasonCode is required")
        DisputeReasonCode reasonCode,

        @Size(max = 4000)
        String evidenceNotes
) {
}
