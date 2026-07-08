package com.eventiq.backend.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;
import com.eventiq.backend.rbac.entity.RoleName;

/**
 * Self-registration payload. {@code requestedRoles} is intentionally
 * restricted at the service layer to {VENDOR, REFERRER, HOST} — a user can
 * never self-assign ADMIN or SUPER_ADMIN through this endpoint; those are
 * granted only by an existing admin via a separate (future, admin/) endpoint.
 */
public record RegisterRequest(

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid address")
        String email,

        @Pattern(regexp = "^\\+?[0-9]{7,15}$", message = "Phone must be 7-15 digits, optionally prefixed with +")
        String phone,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters")
        String password,

        @NotEmpty(message = "At least one role must be requested")
        Set<RoleName> requestedRoles
) {
}
