package com.eventiq.backend.review.repository;

import com.eventiq.backend.review.entity.Review;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, UUID> {

    boolean existsByReviewerIdAndLeadUnlockId(UUID reviewerId, UUID leadUnlockId);

    Optional<Review> findByReviewerIdAndLeadUnlockId(UUID reviewerId, UUID leadUnlockId);

    @Query("""
            SELECT r FROM Review r
            WHERE r.reviewee.id = :revieweeId AND r.moderationStatus = 'PUBLISHED'
              AND (:cursorCreatedAt IS NULL
                   OR r.createdAt < :cursorCreatedAt
                   OR (r.createdAt = :cursorCreatedAt AND r.id < :cursorId))
            ORDER BY r.createdAt DESC, r.id DESC
            """)
    List<Review> findByRevieweeIdWithCursor(
            @Param("revieweeId") UUID revieweeId,
            @Param("cursorCreatedAt") Instant cursorCreatedAt,
            @Param("cursorId") UUID cursorId,
            org.springframework.data.domain.Pageable pageable);
}
