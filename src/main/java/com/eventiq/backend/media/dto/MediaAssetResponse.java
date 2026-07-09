package com.eventiq.backend.media.dto;

import com.eventiq.backend.media.entity.MediaOwnerType;
import java.util.UUID;

public record MediaAssetResponse(
        UUID id,
        MediaOwnerType ownerType,
        UUID ownerId,
        String publicUrl,
        String contentType,
        String status
) {
}
