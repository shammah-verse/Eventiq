package com.eventiq.backend.availability.mapper;

import com.eventiq.backend.availability.dto.AvailabilitySettingsResponse;
import com.eventiq.backend.availability.dto.BlockedDateResponse;
import com.eventiq.backend.availability.entity.VendorAvailability;
import com.eventiq.backend.availability.entity.VendorBlockedDate;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface AvailabilityMapper {

    @Mapping(target = "vendorId", source = "vendor.id")
    AvailabilitySettingsResponse toResponse(VendorAvailability availability);

    @Mapping(target = "date", source = "blockedDate")
    BlockedDateResponse toResponse(VendorBlockedDate blockedDate);
}
