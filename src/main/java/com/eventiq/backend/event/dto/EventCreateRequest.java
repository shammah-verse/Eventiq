package com.eventiq.backend.event.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * The public contract for submitting an event lead. Owned by event/, but
 * bound directly by referral/'s controller — see EventMapper's Javadoc for
 * the reasoning behind that module split.
 */
public record EventCreateRequest(

        @NotNull(message = "Event type is required")
        UUID eventTypeId,

        @NotBlank(message = "Host name is required")
        @Size(max = 255)
        String hostName,

        @NotBlank(message = "Host phone is required")
        @Pattern(regexp = "^\\+?[0-9]{7,15}$", message = "Host phone must be 7-15 digits, optionally prefixed with +")
        String hostPhone,

        @Email(message = "Host email must be a valid address")
        String hostEmail,

        @NotBlank(message = "County is required")
        @Size(max = 128)
        String county,

        @DecimalMin(value = "-90", message = "Latitude must be between -90 and 90")
        @DecimalMax(value = "90", message = "Latitude must be between -90 and 90")
        Double latitude,

        @DecimalMin(value = "-180", message = "Longitude must be between -180 and 180")
        @DecimalMax(value = "180", message = "Longitude must be between -180 and 180")
        Double longitude,

        @DecimalMin(value = "0", message = "Minimum budget cannot be negative")
        BigDecimal budgetMin,

        @DecimalMin(value = "0", message = "Maximum budget cannot be negative")
        BigDecimal budgetMax,

        @NotNull(message = "Event date is required")
        @FutureOrPresent(message = "Event date cannot be in the past")
        LocalDate eventDate,

        @NotEmpty(message = "At least one service is required")
        Set<String> servicesNeeded,

        @Size(max = 4000)
        String notes
) {
}
