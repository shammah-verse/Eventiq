package com.eventiq.backend.vendor.service;

import com.eventiq.backend.common.dto.CursorCodec;
import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.user.service.UserService;
import com.eventiq.backend.vendor.dto.VendorProfileRequest;
import com.eventiq.backend.vendor.dto.VerificationDecisionRequest;
import com.eventiq.backend.vendor.entity.VendorCategory;
import com.eventiq.backend.vendor.entity.VendorProfile;
import com.eventiq.backend.vendor.entity.VerificationStatus;
import com.eventiq.backend.vendor.repository.VendorProfileRepository;
import com.eventiq.backend.vendor.repository.VendorProfileSpecifications;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the VendorProfile lifecycle. Per Section 2's module boundary rule,
 * other modules (search/, availability/, media/) must call into this
 * service's public methods rather than reaching into
 * {@link VendorProfileRepository} directly.
 */
@Service
@RequiredArgsConstructor
public class VendorProfileService {

    private static final Logger log = LoggerFactory.getLogger(VendorProfileService.class);

    private final VendorProfileRepository vendorProfileRepository;
    private final UserService userService;
    private final com.eventiq.backend.audit.service.AuditLogService auditLogService;

    @Transactional
    public VendorProfile createProfile(UUID userId, VendorProfileRequest request) {
        if (vendorProfileRepository.existsByUserId(userId)) {
            throw new ConflictException("VENDOR_PROFILE_ALREADY_EXISTS", "A vendor profile already exists for this account");
        }

        User user = userService.getById(userId);

        VendorProfile profile = new VendorProfile();
        profile.setUser(user);
        applyRequest(profile, request);
        // Every new profile starts unverified — a vendor is not searchable
        // (see search/VendorSearchService) until an admin approves it.
        profile.setVerificationStatus(VerificationStatus.PENDING);

        VendorProfile saved = vendorProfileRepository.save(profile);
        log.info("Created vendor profile {} for user {}", saved.getId(), userId);
        return saved;
    }

    @Transactional
    public VendorProfile updateOwnProfile(UUID userId, VendorProfileRequest request) {
        VendorProfile profile = getByUserId(userId);
        applyRequest(profile, request);
        return vendorProfileRepository.save(profile);
    }

    @Transactional(readOnly = true)
    public VendorProfile getByUserId(UUID userId) {
        return vendorProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("No vendor profile exists for this account"));
    }

    /**
     * Non-throwing variant for authorization checks where "this user has no
     * vendor profile at all" is an expected, normal outcome (e.g. a
     * referrer checking whether they're also the vendor who unlocked a
     * lead) rather than an error condition — using exceptions for that kind
     * of routine control flow is the wrong tool.
     */
    @Transactional(readOnly = true)
    public java.util.Optional<UUID> findOwnedProfileId(UUID userId) {
        return vendorProfileRepository.findByUserId(userId).map(VendorProfile::getId);
    }

    @Transactional(readOnly = true)
    public VendorProfile getById(UUID vendorProfileId) {
        return vendorProfileRepository.findById(vendorProfileId)
                .orElseThrow(() -> ResourceNotFoundException.of("VendorProfile", vendorProfileId));
    }

    /**
     * Admin-only verification decision, gated by the VENDOR_APPROVE
     * permission at the controller layer. Rejection/suspension reasons are
     * logged but not currently persisted on the entity — a future
     * dispute/audit-trail pass (Phase 5's audit/ module) is the right place
     * to store a structured history of these decisions rather than
     * bolting a free-text column onto VendorProfile now.
     */
    @Transactional
    public VendorProfile decideVerification(UUID vendorProfileId, VerificationDecisionRequest decision, UUID adminUserId) {
        VendorProfile profile = getById(vendorProfileId);
        VerificationStatus previousStatus = profile.getVerificationStatus();
        profile.setVerificationStatus(decision.decision());
        VendorProfile saved = vendorProfileRepository.save(profile);
        log.info("Vendor {} verification set to {} (reason: {})",
                vendorProfileId, decision.decision(), decision.reason());

        auditLogService.recordBestEffort(adminUserId, "VENDOR_VERIFICATION_DECISION", "VENDOR_PROFILE", vendorProfileId,
                java.util.Map.of("verificationStatus", previousStatus.name()),
                java.util.Map.of("verificationStatus", decision.decision().name(), "reason", decision.reason() != null ? decision.reason() : ""));

        return saved;
    }

    @Transactional(readOnly = true)
    public long countByVerificationStatus(VerificationStatus status) {
        return vendorProfileRepository.countByVerificationStatus(status);
    }

    /**
     * Public search entry point for search/ (per Section 2, it calls this
     * rather than touching {@link VendorProfileRepository} directly).
     * Always scoped to VERIFIED vendors only — an unverified or
     * rejected/suspended vendor must never appear in public search results,
     * regardless of what filters are requested.
     */
    @Transactional(readOnly = true)
    public CursorPage<VendorProfile> searchVerified(
            String category, String county, BigDecimal minRating, String cursor, int pageSize) {
        CursorCodec.Cursor decoded = cursor != null ? CursorCodec.decode(cursor) : null;

        var spec = VendorProfileSpecifications.allOf(
                VendorProfileSpecifications.isVerified(),
                VendorProfileSpecifications.hasCategory(category),
                VendorProfileSpecifications.hasCounty(county),
                VendorProfileSpecifications.hasMinRating(minRating),
                decoded != null ? VendorProfileSpecifications.before(decoded.createdAt(), decoded.id()) : null);

        var pageable = PageRequest.of(0, pageSize + 1,
                org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Order.desc("createdAt"),
                        org.springframework.data.domain.Sort.Order.desc("id")));

        List<VendorProfile> rows = vendorProfileRepository.findAll(spec, pageable).getContent();

        boolean hasMore = rows.size() > pageSize;
        List<VendorProfile> page = hasMore ? rows.subList(0, pageSize) : rows;
        String nextCursor = hasMore
                ? CursorCodec.encode(page.get(page.size() - 1).getCreatedAt(), page.get(page.size() - 1).getId())
                : null;

        return new CursorPage<>(page, nextCursor, hasMore);
    }

    /**
     * Incrementally updates the running rating average, called by review/
     * whenever a review lands with a vendor as the reviewee. Uses a
     * pessimistic lock on the vendor row (same pattern as WalletService's
     * balance mutations) so two reviews submitted at the same instant can't
     * race and silently drop one from the average.
     */
    @Transactional
    public void recordRating(UUID vendorProfileId, int newRating) {
        VendorProfile profile = vendorProfileRepository.findByIdForUpdate(vendorProfileId)
                .orElseThrow(() -> ResourceNotFoundException.of("VendorProfile", vendorProfileId));

        int previousCount = profile.getRatingCount();
        java.math.BigDecimal previousAvg = profile.getRatingAvg() != null ? profile.getRatingAvg() : java.math.BigDecimal.ZERO;

        java.math.BigDecimal newTotal = previousAvg.multiply(java.math.BigDecimal.valueOf(previousCount))
                .add(java.math.BigDecimal.valueOf(newRating));
        int newCount = previousCount + 1;
        java.math.BigDecimal newAvg = newTotal.divide(java.math.BigDecimal.valueOf(newCount), 2, java.math.RoundingMode.HALF_UP);

        profile.setRatingAvg(newAvg);
        profile.setRatingCount(newCount);
        vendorProfileRepository.save(profile);
    }

    private void applyRequest(VendorProfile profile, VendorProfileRequest request) {
        profile.setBusinessName(request.businessName());
        profile.setCategories(request.categories().stream()
                .map(VendorCategory::name)
                .collect(Collectors.toSet())
                .toArray(new String[0]));
        profile.setBio(request.bio());
        profile.setCounty(request.county());
        profile.setLatitude(request.latitude());
        profile.setLongitude(request.longitude());
        profile.setServiceAreaRadiusKm(request.serviceAreaRadiusKm());
    }
}
