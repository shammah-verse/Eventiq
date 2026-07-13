package com.eventiq.backend.messaging.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MessageSendRequest(

        @NotBlank(message = "Message content is required")
        @Size(max = 4000)
        String content
) {
}
