package com.eventiq.backend.vendor.mapper;

import com.eventiq.backend.vendor.dto.VendorPackageResponse;
import com.eventiq.backend.vendor.dto.VendorProfileResponse;
import com.eventiq.backend.vendor.entity.VendorPackage;
import com.eventiq.backend.vendor.entity.VendorProfile;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface VendorMapper {

    @Mapping(target = "userId", source = "user.id")
    @Mapping(target = "categories", source = "categories", qualifiedByName = "arrayToSet")
    VendorProfileResponse toResponse(VendorProfile profile);

    VendorPackageResponse toResponse(VendorPackage vendorPackage);

    @org.mapstruct.Named("arrayToSet")
    default Set<String> arrayToSet(String[] categories) {
        if (categories == null) {
            return Set.of();
        }
        return Arrays.stream(categories).collect(Collectors.toUnmodifiableSet());
    }
}
