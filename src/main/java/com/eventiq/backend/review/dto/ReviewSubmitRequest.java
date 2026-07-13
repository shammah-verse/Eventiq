package com.eventiq.backend.review.dto;

import com.eventiq.backend.review.entity.ReviewContext;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record ReviewSubmitRequest(

        @NotNull(message = "revieweeId is required")
        UUID revieweeId,

        @NotNull(message = "context is required")
        ReviewContext context,

        /** If set, anchors the review to a real completed transaction — see Review entity Javadoc on "verified". */
        UUID leadUnlockId,

        @Min(value = 1, message = "Rating must be between 1 and 5")
        @Max(value = 5, message = "Rating must be between 1 and 5")
        int rating,

        @Size(max = 2000)
        String comment
) {
}
