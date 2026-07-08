package com.eventiq.backend.common.dto;

import java.util.List;

/**
 * Cursor-based page response. Per Section 7, list endpoints (leads, vendors,
 * reviews, and — once built — this pattern extends to every module) must use
 * cursor pagination rather than offset pagination, which degrades badly on
 * large tables and is unstable under concurrent writes.
 *
 * The cursor is an opaque, base64-encoded token; callers must not attempt to
 * parse or construct it themselves. No module currently needs this (Phase 1
 * has no list endpoints yet), but it's established here so every module that
 * adds one in Phase 2+ follows the same contract instead of reinventing
 * offset pagination under time pressure.
 */
public record CursorPage<T>(
        List<T> items,
        String nextCursor,
        boolean hasMore
) {

    public static <T> CursorPage<T> empty() {
        return new CursorPage<>(List.of(), null, false);
    }
}
