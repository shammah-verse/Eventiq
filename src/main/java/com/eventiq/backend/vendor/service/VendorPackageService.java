package com.eventiq.backend.vendor.service;

import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.vendor.dto.VendorPackageRequest;
import com.eventiq.backend.vendor.entity.VendorPackage;
import com.eventiq.backend.vendor.entity.VendorProfile;
import com.eventiq.backend.vendor.repository.VendorPackageRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VendorPackageService {

    private final VendorPackageRepository vendorPackageRepository;
    private final VendorProfileService vendorProfileService;

    @Transactional
    public VendorPackage create(UUID userId, VendorPackageRequest request) {
        VendorProfile profile = vendorProfileService.getByUserId(userId);
        validatePriceRange(request);

        VendorPackage vendorPackage = new VendorPackage();
        vendorPackage.setVendor(profile);
        applyRequest(vendorPackage, request);

        return vendorPackageRepository.save(vendorPackage);
    }

    @Transactional
    public VendorPackage update(UUID userId, UUID packageId, VendorPackageRequest request) {
        VendorProfile profile = vendorProfileService.getByUserId(userId);
        validatePriceRange(request);

        VendorPackage vendorPackage = vendorPackageRepository.findByIdAndVendorId(packageId, profile.getId())
                .orElseThrow(() -> ResourceNotFoundException.of("VendorPackage", packageId));

        applyRequest(vendorPackage, request);
        return vendorPackageRepository.save(vendorPackage);
    }

    @Transactional
    public void delete(UUID userId, UUID packageId) {
        VendorProfile profile = vendorProfileService.getByUserId(userId);
        VendorPackage vendorPackage = vendorPackageRepository.findByIdAndVendorId(packageId, profile.getId())
                .orElseThrow(() -> ResourceNotFoundException.of("VendorPackage", packageId));
        vendorPackageRepository.delete(vendorPackage);
    }

    @Transactional(readOnly = true)
    public List<VendorPackage> listForVendor(UUID vendorProfileId) {
        return vendorPackageRepository.findByVendorIdOrderByCreatedAtDesc(vendorProfileId);
    }

    private void validatePriceRange(VendorPackageRequest request) {
        if (request.priceMin() != null && request.priceMax() != null
                && request.priceMin().compareTo(request.priceMax()) > 0) {
            throw new BadRequestException("INVALID_PRICE_RANGE", "priceMin cannot be greater than priceMax");
        }
    }

    private void applyRequest(VendorPackage vendorPackage, VendorPackageRequest request) {
        vendorPackage.setName(request.name());
        vendorPackage.setDescription(request.description());
        vendorPackage.setPriceMin(request.priceMin());
        vendorPackage.setPriceMax(request.priceMax());
    }
}
