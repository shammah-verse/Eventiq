package com.eventiq.backend.media.dto;

import java.util.UUID;

public record MediaUploadUrlResponse(
        UUID assetId,
        String uploadUrl,
        String storageKey,
        long expiresInSeconds
) {
}
