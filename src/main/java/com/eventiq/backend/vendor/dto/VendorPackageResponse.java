package com.eventiq.backend.vendor.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record VendorPackageResponse(
        UUID id,
        String name,
        String description,
        BigDecimal priceMin,
        BigDecimal priceMax,
        boolean active
) {
}
