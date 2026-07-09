package com.eventiq.backend.vendor.dto;

import com.eventiq.backend.vendor.entity.VendorCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record VendorProfileRequest(

        @NotBlank(message = "Business name is required")
        @Size(max = 255, message = "Business name must be 255 characters or fewer")
        String businessName,

        @NotEmpty(message = "At least one category is required")
        Set<VendorCategory> categories,

        @Size(max = 4000, message = "Bio must be 4000 characters or fewer")
        String bio,

        @Size(max = 128)
        String county,

        @Min(value = 1, message = "Service area radius must be at least 1km")
        @Max(value = 500, message = "Service area radius must be 500km or less")
        Integer serviceAreaRadiusKm
) {
}
