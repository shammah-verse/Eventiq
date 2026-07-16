package com.eventiq.backend.review.controller;

import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.review.dto.ReviewResponse;
import com.eventiq.backend.review.dto.ReviewSubmitRequest;
import com.eventiq.backend.review.entity.ModerationStatus;
import com.eventiq.backend.review.entity.Review;
import com.eventiq.backend.review.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Reviews", description = "Ratings between transaction participants, with moderation")
public class ReviewController {

    private final ReviewService reviewService;

    @PostMapping("/api/v1/reviews")
    @Operation(summary = "Submit a review, optionally anchored to a completed transaction for a verified badge")
    public ResponseEntity<ReviewResponse> submit(
            @Valid @RequestBody ReviewSubmitRequest request, Authentication authentication) {
        Review review = reviewService.submit((UUID) authentication.getPrincipal(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(review));
    }

    @GetMapping("/api/v1/users/{userId}/reviews")
    @Operation(summary = "List published reviews received by a user, most recent first")
    public ResponseEntity<CursorPage<ReviewResponse>> listForUser(
            @PathVariable UUID userId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        var page = reviewService.listForReviewee(userId, cursor, limit);
        var mapped = page.items().stream().map(this::toResponse).toList();
        return ResponseEntity.ok(new CursorPage<>(mapped, page.nextCursor(), page.hasMore()));
    }

    @PatchMapping("/api/v1/admin/reviews/{reviewId}/remove")
    @PreAuthorize("hasAuthority('REVIEW_MODERATE')")
    @Operation(summary = "Remove a review from public display")
    public ResponseEntity<ReviewResponse> remove(@PathVariable UUID reviewId, Authentication authentication) {
        return ResponseEntity.ok(toResponse(reviewService.moderate(
                reviewId, ModerationStatus.REMOVED, (UUID) authentication.getPrincipal())));
    }

    @PatchMapping("/api/v1/admin/reviews/{reviewId}/restore")
    @PreAuthorize("hasAuthority('REVIEW_MODERATE')")
    @Operation(summary = "Restore a previously removed review")
    public ResponseEntity<ReviewResponse> restore(@PathVariable UUID reviewId, Authentication authentication) {
        return ResponseEntity.ok(toResponse(reviewService.moderate(
                reviewId, ModerationStatus.PUBLISHED, (UUID) authentication.getPrincipal())));
    }

    private ReviewResponse toResponse(Review review) {
        return new ReviewResponse(
                review.getId(), review.getReviewer().getId(), review.getReviewee().getId(),
                review.getContext().name(), review.getRating(), review.getComment(),
                review.isVerified(), review.getCreatedAt());
    }
}
