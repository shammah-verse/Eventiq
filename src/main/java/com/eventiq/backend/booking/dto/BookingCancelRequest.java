package com.eventiq.backend.booking.dto;

import jakarta.validation.constraints.Size;

public record BookingCancelRequest(

        @Size(max = 1000)
        String reason
) {
}
