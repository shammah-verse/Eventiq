package com.eventiq.backend.admin.dto;

import com.eventiq.backend.user.entity.UserStatus;
import jakarta.validation.constraints.NotNull;

public record UserStatusChangeRequest(

        @NotNull(message = "status is required")
        UserStatus status
) {
}
