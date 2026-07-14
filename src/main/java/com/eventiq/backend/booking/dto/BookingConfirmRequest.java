package com.eventiq.backend.booking.dto;

import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

public record BookingConfirmRequest(

        @DecimalMin(value = "0", message = "Booking fee cannot be negative")
        BigDecimal bookingFeeAmount
) {
}
