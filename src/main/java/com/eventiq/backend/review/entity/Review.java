package com.eventiq.backend.review.entity;

import com.eventiq.backend.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * A rating + comment between two platform users. {@code leadUnlockId} is
 * what makes a review "verified" — a review anchored to a real completed
 * transaction (a LeadUnlock) carries more trust signal than a bare
 * self-declared rating, so it's surfaced separately at the DTO layer
 * rather than mixed indistinguishably with unanchored ones.
 * {@code leadUnlockId} is deliberately a raw UUID column rather than a
 * mapped association — this module only ever needs the id for the
 * uniqueness/verification check, never the full LeadUnlock entity, so a
 * plain column avoids pulling in a cross-module JPA association where a
 * simple id reference does the job.
 */
@Entity
@Table(name = "reviews")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "context", "rating"})
public class Review {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private User reviewer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewee_id", nullable = false)
    private User reviewee;

    @Enumerated(EnumType.STRING)
    @Column(name = "context", nullable = false, length = 32)
    private ReviewContext context;

    @Column(name = "lead_unlock_id")
    private UUID leadUnlockId;

    @Column(name = "rating", nullable = false)
    private int rating;

    @Column(name = "comment", length = 2000)
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "moderation_status", nullable = false, length = 24)
    private ModerationStatus moderationStatus = ModerationStatus.PUBLISHED;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public boolean isVerified() {
        return leadUnlockId != null;
    }
}
