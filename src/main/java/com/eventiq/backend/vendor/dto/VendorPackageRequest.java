package com.eventiq.backend.vendor.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record VendorPackageRequest(

        @NotBlank(message = "Package name is required")
        @Size(max = 255)
        String name,

        @Size(max = 4000)
        String description,

        @DecimalMin(value = "0", message = "Minimum price cannot be negative")
        BigDecimal priceMin,

        @DecimalMin(value = "0", message = "Maximum price cannot be negative")
        BigDecimal priceMax
) {
}
