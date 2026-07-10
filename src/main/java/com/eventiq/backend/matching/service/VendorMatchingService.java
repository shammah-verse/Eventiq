package com.eventiq.backend.matching.service;

import com.eventiq.backend.availability.service.AvailabilityService;
import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.event.mapper.EventMapper;
import com.eventiq.backend.lead.service.LeadService;
import com.eventiq.backend.matching.dto.MatchedLeadResult;
import com.eventiq.backend.vendor.entity.VendorProfile;
import com.eventiq.backend.vendor.service.VendorProfileService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ranks OPEN leads for a vendor by distance, filtered by availability — the
 * PostGIS-backed "browse leads near me" surface Section 5.1 describes:
 * "matching/ should surface leads as available to rank order of best-fit
 * vendors ... the matching score determines who's shown the lead
 * prominently, not who's guaranteed to get it." The actual unlock is still
 * a race handled entirely by lead/'s exclusivity locking — this module has
 * zero influence over who wins that race, only over what a given vendor
 * sees and in what order.
 *
 * Every event/host field here is contact-masked (see LeadService.resolveContactVisibility)
 * since, by definition, nothing surfaced in this browse view has been
 * unlocked yet.
 */
@Service
@RequiredArgsConstructor
public class VendorMatchingService {

    /** Fallback search radius when a vendor hasn't set their own service_area_radius_km. */
    private static final int DEFAULT_RADIUS_KM = 25;
    private static final int MAX_RESULTS = 50;

    private final LeadService leadService;
    private final VendorProfileService vendorProfileService;
    private final AvailabilityService availabilityService;
    private final EventMapper eventMapper;

    @Transactional(readOnly = true)
    public List<MatchedLeadResult> findNearbyOpenLeads(java.util.UUID vendorUserId, Integer limit) {
        VendorProfile vendor = vendorProfileService.getByUserId(vendorUserId);
        if (!vendor.isVerified()) {
            throw new BadRequestException("VENDOR_NOT_VERIFIED", "Only verified vendors can browse leads");
        }
        if (vendor.getLatitude() == null || vendor.getLongitude() == null) {
            throw new BadRequestException("VENDOR_LOCATION_NOT_SET",
                    "Set your location (latitude/longitude) on your vendor profile before browsing nearby leads");
        }

        int radiusKm = vendor.getServiceAreaRadiusKm() != null ? vendor.getServiceAreaRadiusKm() : DEFAULT_RADIUS_KM;
        int resultLimit = normalizeLimit(limit);

        var nearby = leadService.findOpenLeadsNear(vendor.getLatitude(), vendor.getLongitude(), radiusKm * 1000.0, resultLimit * 2);

        return nearby.stream()
                .map(candidate -> {
                    var lead = leadService.getById(candidate.leadId());
                    var visibility = leadService.resolveContactVisibility(candidate.leadId(), vendorUserId);
                    boolean availableOnDate = availabilityService.isAvailableOn(vendor.getId(), visibility.event().getEventDate());
                    return new MatchedLeadResult(
                            lead.getId(),
                            eventMapper.toMaskedResponse(visibility.event()),
                            Math.round(candidate.distanceMeters() / 100.0) / 10.0,
                            availableOnDate);
                })
                // Leads on a date the vendor has explicitly blocked are
                // filtered out entirely rather than just deprioritized —
                // showing a lead the vendor already told the system they
                // can't take is actively unhelpful, not just suboptimal.
                .filter(MatchedLeadResult::availableOnDate)
                .limit(resultLimit)
                .toList();
    }

    private int normalizeLimit(Integer requested) {
        if (requested == null || requested <= 0) {
            return 20;
        }
        return Math.min(requested, MAX_RESULTS);
    }
}
