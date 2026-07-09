package com.eventiq.backend.vendor.repository;

import com.eventiq.backend.vendor.entity.VendorProfile;
import com.eventiq.backend.vendor.entity.VerificationStatus;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/**
 * Composable search filters for {@link VendorProfile}. Lives inside vendor/
 * (not search/) because it queries vendor/'s own repository directly —
 * search/ calls {@code VendorProfileService.searchVerified(...)} instead of
 * touching this, per Section 2's module boundary rule.
 */
public final class VendorProfileSpecifications {

    private VendorProfileSpecifications() {
    }

    public static Specification<VendorProfile> isVerified() {
        return (root, query, cb) -> cb.equal(root.get("verificationStatus"), VerificationStatus.VERIFIED);
    }

    /**
     * Postgres {@code array_position(array, element)} returns the element's
     * 1-based index, or NULL if it isn't present — exactly the "does this
     * text[] column contain this value" check we need, expressed as a
     * function call the Criteria API can wrap in an isNotNull predicate.
     */
    public static Specification<VendorProfile> hasCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        return (root, query, cb) -> cb.isNotNull(
                cb.function("array_position", Integer.class, root.get("categories"), cb.literal(category)));
    }

    public static Specification<VendorProfile> hasCounty(String county) {
        if (county == null || county.isBlank()) {
            return null;
        }
        return (root, query, cb) -> cb.equal(cb.lower(root.get("county")), county.toLowerCase());
    }

    public static Specification<VendorProfile> hasMinRating(BigDecimal minRating) {
        if (minRating == null) {
            return null;
        }
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("ratingAvg"), minRating);
    }

    /** Keyset predicate: (createdAt, id) strictly before the given cursor position, ordered descending. */
    public static Specification<VendorProfile> before(Instant cursorCreatedAt, UUID cursorId) {
        if (cursorCreatedAt == null || cursorId == null) {
            return null;
        }
        return (root, query, cb) -> {
            Predicate earlier = cb.lessThan(root.get("createdAt"), cursorCreatedAt);
            Predicate sameInstantEarlierId = cb.and(
                    cb.equal(root.get("createdAt"), cursorCreatedAt),
                    cb.lessThan(root.get("id"), cursorId));
            return cb.or(earlier, sameInstantEarlierId);
        };
    }

    @SafeVarargs
    public static Specification<VendorProfile> allOf(Specification<VendorProfile>... specs) {
        Specification<VendorProfile> combined = Specification.where(null);
        for (Specification<VendorProfile> spec : specs) {
            if (spec != null) {
                combined = combined.and(spec);
            }
        }
        return combined;
    }
}
