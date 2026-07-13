package com.eventiq.backend.messaging.entity;

import com.eventiq.backend.lead.entity.Lead;
import com.eventiq.backend.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * A conversation about a specific Lead, between the referrer who submitted
 * it and one vendor. Scoped to (lead, vendor) pairs rather than being a
 * generic user-to-user DM — messaging in this system exists specifically
 * to let a vendor ask a referrer clarifying questions about a lead, pre- or
 * post-unlock, not as a general chat feature.
 *
 * Not modeled as referrer<->host: the Host has no user account anywhere in
 * this schema (see LeadService.getUnlockParticipants' Javadoc for the same
 * constraint affecting review/), so there is no "host" party to converse
 * with directly — only the referrer, who has the real relationship with
 * the host and can relay anything necessary.
 */
@Entity
@Table(name = "conversations")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id"})
public class Conversation {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lead_id", nullable = false)
    private Lead lead;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "referrer_id", nullable = false)
    private User referrer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_user_id", nullable = false)
    private User vendorUser;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
