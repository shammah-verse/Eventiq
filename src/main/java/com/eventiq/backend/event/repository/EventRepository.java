package com.eventiq.backend.event.repository;

import com.eventiq.backend.event.entity.Event;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, UUID> {

    Optional<Event> findByIdAndReferrerId(UUID id, UUID referrerId);

    /**
     * Keyset ("cursor") pagination ordered by (createdAt, id) descending —
     * the pair is needed as the tiebreaker because createdAt alone is not
     * guaranteed unique. See CursorPage's Javadoc for why this pattern is
     * used instead of OFFSET across every list endpoint.
     */
    @Query("""
            SELECT e FROM Event e
            WHERE e.referrer.id = :referrerId
              AND (:cursorCreatedAt IS NULL
                   OR e.createdAt < :cursorCreatedAt
                   OR (e.createdAt = :cursorCreatedAt AND e.id < :cursorId))
            ORDER BY e.createdAt DESC, e.id DESC
            """)
    List<Event> findByReferrerIdWithCursor(
            @Param("referrerId") UUID referrerId,
            @Param("cursorCreatedAt") Instant cursorCreatedAt,
            @Param("cursorId") UUID cursorId,
            org.springframework.data.domain.Pageable pageable);
}
