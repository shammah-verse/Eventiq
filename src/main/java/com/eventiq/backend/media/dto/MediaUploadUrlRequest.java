package com.eventiq.backend.media.dto;

import com.eventiq.backend.media.entity.MediaOwnerType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record MediaUploadUrlRequest(

        @NotNull(message = "ownerType is required")
        MediaOwnerType ownerType,

        @NotNull(message = "ownerId is required")
        java.util.UUID ownerId,

        @NotNull(message = "contentType is required")
        @Pattern(regexp = "^image/(jpeg|png|webp)$",
                message = "contentType must be one of image/jpeg, image/png, image/webp")
        String contentType
) {
}
