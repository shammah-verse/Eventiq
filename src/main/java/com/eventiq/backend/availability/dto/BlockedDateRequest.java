package com.eventiq.backend.availability.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record BlockedDateRequest(

        @NotNull(message = "Date is required")
        @FutureOrPresent(message = "Blocked date cannot be in the past")
        LocalDate date,

        @Size(max = 255)
        String reason
) {
}
