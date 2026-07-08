package com.eventiq.backend.auth.dto;

/**
 * Issued on register/login/refresh. {@code expiresInSeconds} describes the
 * access token's lifetime so clients can proactively refresh instead of
 * discovering expiry via a failed request.
 */
public record TokenResponse(
        String accessToken,
        String refreshToken,
        long expiresInSeconds
) {
}
