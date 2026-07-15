package com.eventiq.backend.notification.entity;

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
 * An in-app notification. This iteration only implements the in-app
 * channel (a row a user reads via GET /api/v1/notifications/me) — email/SMS
 * dispatch is listed in the entity name ("type and dispatch") per Section 4
 * but no email/SMS provider is configured anywhere in this codebase yet, so
 * building that dispatch layer now would be untestable dead code. The
 * {@code type} field is deliberately provider-agnostic so adding real
 * dispatch later is additive (a new listener reacting to the same
 * creation event), not a rewrite of this entity.
 */
@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
@ToString(of = {"id", "type", "read"})
public class Notification {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "type", nullable = false, length = 64)
    private String type;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "body", length = 2000)
    private String body;

    @Column(name = "read", nullable = false)
    private boolean read = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
}
