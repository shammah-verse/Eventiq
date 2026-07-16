package com.eventiq.backend.admin.controller;

import com.eventiq.backend.admin.dto.UserStatusChangeRequest;
import com.eventiq.backend.admin.dto.UserSummaryResponse;
import com.eventiq.backend.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The USER_MANAGE-permission-gated capability seeded since Phase 1's
 * foundation migration but never given an endpoint until now. Deliberately
 * narrow — account status only (active/suspend/deactivate), not a general
 * user-editing surface. Role assignment beyond self-registration's
 * self-assignable set (Section 3) has no admin endpoint in this codebase;
 * that's a reasonable next addition but wasn't specified clearly enough by
 * the source spec to build with confidence about the right authorization
 * shape (should any ADMIN be able to grant SUPER_ADMIN? almost certainly
 * not, but the spec doesn't say who can, so this is left undone rather
 * than guessed at).
 */
@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('USER_MANAGE')")
@Tag(name = "Admin: Users", description = "Account status management")
public class AdminUserController {

    private final UserService userService;

    @PatchMapping("/{userId}/status")
    @Operation(summary = "Set a user account's status (ACTIVE, SUSPENDED, DEACTIVATED)")
    public ResponseEntity<UserSummaryResponse> setStatus(
            @PathVariable UUID userId, @Valid @RequestBody UserStatusChangeRequest request, Authentication authentication) {
        var user = userService.setStatus(userId, request.status(), (UUID) authentication.getPrincipal());
        return ResponseEntity.ok(new UserSummaryResponse(user.getId(), user.getEmail(), user.getStatus().name()));
    }
}
