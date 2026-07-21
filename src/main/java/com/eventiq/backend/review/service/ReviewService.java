package com.eventiq.backend.review.service;

import com.eventiq.backend.common.dto.CursorCodec;
import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ForbiddenException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.lead.service.LeadService;
import com.eventiq.backend.review.dto.ReviewSubmitRequest;
import com.eventiq.backend.review.entity.ModerationStatus;
import com.eventiq.backend.review.entity.Review;
import com.eventiq.backend.review.repository.ReviewRepository;
import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.user.service.UserService;
import com.eventiq.backend.vendor.service.VendorProfileService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * See {@link com.eventiq.backend.lead.service.LeadService#getUnlockParticipants}'s
 * Javadoc for the scoping decision on HOST_TO_VENDOR/VENDOR_TO_HOST
 * contexts given Host has no user account in this schema.
 */
@Service
@RequiredArgsConstructor
public class ReviewService {

    private static final Logger log = LoggerFactory.getLogger(ReviewService.class);
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final ReviewRepository reviewRepository;
    private final UserService userService;
    private final LeadService leadService;
    private final VendorProfileService vendorProfileService;
    private final com.eventiq.backend.audit.service.AuditLogService auditLogService;

    @Transactional
    public Review submit(UUID reviewerId, ReviewSubmitRequest request) {
        if (reviewerId.equals(request.revieweeId())) {
            throw new BadRequestException("CANNOT_REVIEW_SELF", "You cannot review yourself");
        }

        if (request.leadUnlockId() != null) {
            var participants = leadService.getUnlockParticipants(request.leadUnlockId());
            if (!participants.includes(reviewerId) || !participants.otherParty(reviewerId).equals(request.revieweeId())) {
                throw new ForbiddenException("NOT_A_TRANSACTION_PARTICIPANT",
                        "You can only leave a verified review for the other party in this transaction");
            }
            if (reviewRepository.existsByReviewerIdAndLeadUnlockId(reviewerId, request.leadUnlockId())) {
                throw new ConflictException("REVIEW_ALREADY_EXISTS", "You have already reviewed this transaction");
            }
        }

        User reviewer = userService.getById(reviewerId);
        User reviewee = userService.getById(request.revieweeId());

        Review review = new Review();
        review.setReviewer(reviewer);
        review.setReviewee(reviewee);
        review.setContext(request.context());
        review.setLeadUnlockId(request.leadUnlockId());
        review.setRating(request.rating());
        review.setComment(request.comment());

        Review saved = reviewRepository.save(review);
        log.info("Review {} submitted by {} for {} (rating {}, verified={})",
                saved.getId(), reviewerId, request.revieweeId(), request.rating(), saved.isVerified());

        // If the reviewee has a vendor profile, feed the rating into their
        // running average. A no-op (via the not-found check) for reviewees
        // who aren't vendors at all — most REFERRER_RATING reviews target a
        // referrer, who has no VendorProfile to update.
        vendorProfileService.findOwnedProfileId(request.revieweeId())
                .ifPresent(vendorProfileId -> vendorProfileService.recordRating(vendorProfileId, request.rating()));

        return saved;
    }

    @Transactional
    public Review moderate(UUID reviewId, ModerationStatus status, UUID adminUserId) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> ResourceNotFoundException.of("Review", reviewId));
        ModerationStatus previousStatus = review.getModerationStatus();
        review.setModerationStatus(status);
        Review saved = reviewRepository.save(review);
        log.info("Review {} moderation status set to {}", reviewId, status);

        auditLogService.recordBestEffort(adminUserId, "REVIEW_MODERATION_DECISION", "REVIEW", reviewId,
                java.util.Map.of("moderationStatus", previousStatus.name()),
                java.util.Map.of("moderationStatus", status.name()));

        return saved;
    }

    @Transactional(readOnly = true)
    public CursorPage<Review> listForReviewee(UUID revieweeId, String cursor, Integer limit) {
        int pageSize = normalizePageSize(limit);
        CursorCodec.Cursor decoded = cursor != null ? CursorCodec.decode(cursor) : null;

        List<Review> rows = reviewRepository.findByRevieweeIdWithCursor(
                revieweeId,
                decoded != null ? decoded.createdAt() : null,
                decoded != null ? decoded.id() : null,
                PageRequest.of(0, pageSize + 1));

        boolean hasMore = rows.size() > pageSize;
        List<Review> page = hasMore ? rows.subList(0, pageSize) : rows;
        String nextCursor = hasMore
                ? CursorCodec.encode(page.get(page.size() - 1).getCreatedAt(), page.get(page.size() - 1).getId())
                : null;

        return new CursorPage<>(page, nextCursor, hasMore);
    }

    private int normalizePageSize(Integer requested) {
        if (requested == null || requested <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(requested, MAX_PAGE_SIZE);
    }
}
