package com.eventiq.backend.availability.service;

import com.eventiq.backend.availability.dto.AvailabilitySettingsRequest;
import com.eventiq.backend.availability.dto.BlockedDateRequest;
import com.eventiq.backend.availability.entity.VendorAvailability;
import com.eventiq.backend.availability.entity.VendorBlockedDate;
import com.eventiq.backend.availability.repository.VendorAvailabilityRepository;
import com.eventiq.backend.availability.repository.VendorBlockedDateRepository;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.vendor.entity.VendorProfile;
import com.eventiq.backend.vendor.service.VendorProfileService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages a vendor's booking calendar: working-hours settings and specific
 * blocked-out dates. {@link #isAvailableOn} is exposed as this module's
 * public read API for matching/ (Phase 3) to consult without reaching into
 * this module's repositories directly, per Section 2's module boundary rule.
 */
@Service
@RequiredArgsConstructor
public class AvailabilityService {

    private final VendorAvailabilityRepository availabilityRepository;
    private final VendorBlockedDateRepository blockedDateRepository;
    private final VendorProfileService vendorProfileService;

    @Transactional
    public VendorAvailability getOrCreateForOwner(UUID userId) {
        VendorProfile profile = vendorProfileService.getByUserId(userId);
        return availabilityRepository.findByVendorId(profile.getId())
                .orElseGet(() -> {
                    VendorAvailability availability = new VendorAvailability();
                    availability.setVendor(profile);
                    return availabilityRepository.save(availability);
                });
    }

    @Transactional
    public VendorAvailability updateSettings(UUID userId, AvailabilitySettingsRequest request) {
        VendorAvailability availability = getOrCreateForOwner(userId);
        availability.setWorkingHours(request.workingHours());
        availability.setMaxDailyBookings(request.maxDailyBookings());
        availability.setAutoAccept(request.autoAccept());
        return availabilityRepository.save(availability);
    }

    @Transactional
    public VendorBlockedDate addBlockedDate(UUID userId, BlockedDateRequest request) {
        VendorProfile profile = vendorProfileService.getByUserId(userId);

        if (blockedDateRepository.existsByVendorIdAndBlockedDate(profile.getId(), request.date())) {
            throw new ConflictException("DATE_ALREADY_BLOCKED", "This date is already blocked");
        }

        VendorBlockedDate blockedDate = new VendorBlockedDate();
        blockedDate.setVendor(profile);
        blockedDate.setBlockedDate(request.date());
        blockedDate.setReason(request.reason());
        return blockedDateRepository.save(blockedDate);
    }

    @Transactional
    public void removeBlockedDate(UUID userId, UUID blockedDateId) {
        VendorProfile profile = vendorProfileService.getByUserId(userId);
        VendorBlockedDate blockedDate = blockedDateRepository.findById(blockedDateId)
                .filter(bd -> bd.getVendor().getId().equals(profile.getId()))
                .orElseThrow(() -> ResourceNotFoundException.of("BlockedDate", blockedDateId));
        blockedDateRepository.delete(blockedDate);
    }

    @Transactional(readOnly = true)
    public List<VendorBlockedDate> listBlockedDatesForOwner(UUID userId) {
        VendorProfile profile = vendorProfileService.getByUserId(userId);
        return blockedDateRepository.findByVendorIdOrderByBlockedDateAsc(profile.getId());
    }

    /** Public read API for other modules (e.g. matching/, Phase 3+). */
    @Transactional(readOnly = true)
    public boolean isAvailableOn(UUID vendorProfileId, LocalDate date) {
        return !blockedDateRepository.existsByVendorIdAndBlockedDate(vendorProfileId, date);
    }
}
