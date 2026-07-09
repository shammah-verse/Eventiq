package com.eventiq.backend.search.service;

import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.search.dto.VendorSearchResult;
import com.eventiq.backend.vendor.entity.VendorProfile;
import com.eventiq.backend.vendor.service.VendorProfileService;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Calls through {@link VendorProfileService}'s public search method rather
 * than any vendor/ repository directly, per Section 2. This module's own
 * job is just the search-facing DTO shape and result caching.
 *
 * Caching only covers the first page of a given filter combination
 * (Section 7: "short TTL, ~60s"). Deeper pages (cursor present) always hit
 * the database directly — caching every possible cursor position would
 * multiply cache entries per filter combination for comparatively little
 * benefit, since the overwhelming majority of search traffic never leaves
 * page one. Invalidation is TTL-only (natural 60s expiry via CacheConfig),
 * not triggered by vendor/availability writes — a 60-second staleness
 * window on "vendor X is now verified/updated their profile" is an
 * acceptable tradeoff for a browse/search endpoint, not a correctness bug.
 */
@Service
@RequiredArgsConstructor
public class VendorSearchService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final VendorProfileService vendorProfileService;

    public CursorPage<VendorSearchResult> search(String category, String county, BigDecimal minRating, String cursor, Integer limit) {
        int pageSize = normalizePageSize(limit);
        return cursor == null
                ? searchFirstPageCached(normalize(category), normalize(county), minRating, pageSize)
                : searchUncached(normalize(category), normalize(county), minRating, cursor, pageSize);
    }

    @Cacheable(
            value = "vendorSearch",
            key = "#category + ':' + #county + ':' + #minRating + ':' + #pageSize")
    public CursorPage<VendorSearchResult> searchFirstPageCached(String category, String county, BigDecimal minRating, int pageSize) {
        return searchUncached(category, county, minRating, null, pageSize);
    }

    private CursorPage<VendorSearchResult> searchUncached(
            String category, String county, BigDecimal minRating, String cursor, int pageSize) {
        CursorPage<VendorProfile> page = vendorProfileService.searchVerified(category, county, minRating, cursor, pageSize);
        var results = page.items().stream().map(this::toResult).toList();
        return new CursorPage<>(results, page.nextCursor(), page.hasMore());
    }

    private VendorSearchResult toResult(VendorProfile profile) {
        Set<String> categories = Arrays.stream(profile.getCategories())
                .collect(Collectors.toUnmodifiableSet());
        return new VendorSearchResult(
                profile.getId(),
                profile.getBusinessName(),
                categories,
                profile.getCounty(),
                profile.getRatingAvg(),
                profile.getRatingCount());
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private int normalizePageSize(Integer requested) {
        if (requested == null || requested <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(requested, MAX_PAGE_SIZE);
    }
}
