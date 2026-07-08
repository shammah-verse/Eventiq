package com.eventiq.backend.rbac.entity;

import com.eventiq.backend.common.entity.BaseAuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * A granular, admin-manageable permission (e.g. {@code LEAD_UNLOCK},
 * {@code WALLET_WITHDRAW_APPROVE}). Roles are collections of permissions;
 * controllers enforce access via {@code @PreAuthorize("hasAuthority('...')")}
 * against permission names, never against role names directly, so what a
 * role can do can be changed from an admin panel later without a redeploy
 * (Section 3).
 */
@Entity
@Table(name = "permissions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(callSuper = false, of = "name")
@ToString(of = {"name"})
public class Permission extends BaseAuditableEntity {

    @Column(name = "name", nullable = false, unique = true, length = 96)
    private String name;

    @Column(name = "description")
    private String description;
}
