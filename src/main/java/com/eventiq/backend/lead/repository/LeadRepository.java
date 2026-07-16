package com.eventiq.backend.lead.repository;

import com.eventiq.backend.lead.entity.Lead;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeadRepository extends JpaRepository<Lead, UUID> {

    Optional<Lead> findByEventId(UUID eventId);

    long countByStatus(com.eventiq.backend.lead.entity.LeadStatus status);

    /**
     * The exclusivity lock itself — see Lead's and LeadLockService's
     * Javadoc. Every vendor racing to unlock the same lead calls this;
     * exactly one gets the row lock first, transitions the status, and
     * commits (releasing the lock) before any other waiting transaction
     * proceeds to see the now-non-OPEN status and reject cleanly.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Lead l WHERE l.id = :id")
    Optional<Lead> findByIdForUpdate(@Param("id") UUID id);

    /** Used by the reaper job — a plain (non-locking) scan is fine here since each stuck row is then locked individually before being reverted. */
    @Query("SELECT l.id FROM Lead l WHERE l.status = 'PENDING_PAYMENT' AND l.paymentLockExpiresAt < :now")
    List<UUID> findExpiredPendingPaymentLeadIds(@Param("now") Instant now);

    /**
     * Native query for matching/: OPEN leads whose event has a geo point
     * within radiusMeters of the given point, nearest first. Lives here
     * (not in matching/) because it's fundamentally a Lead⋈Event query and
     * lead/ already owns both the Lead repository and the join logic for
     * "which leads are actually open" — matching/ calls this via
     * LeadService rather than writing its own SQL against tables it
     * doesn't own, per Section 2's module boundary rule. Returns raw rows
     * (lead id, distance in meters); callers hydrate only the page they'll
     * actually display.
     */
    @Query(value = """
            SELECT l.id AS lead_id, ST_Distance(ev.geog, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography) AS distance_meters
            FROM leads l
            JOIN events ev ON ev.id = l.event_id
            WHERE l.status = 'OPEN'
              AND ev.geog IS NOT NULL
              AND ST_DWithin(ev.geog, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, :radiusMeters)
            ORDER BY distance_meters ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<Object[]> findOpenLeadsNear(
            @Param("lat") double latitude, @Param("lng") double longitude,
            @Param("radiusMeters") double radiusMeters, @Param("limit") int limit);
}
