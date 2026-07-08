package com.eventiq.backend.auth.service;

import com.eventiq.backend.auth.entity.RefreshToken;
import com.eventiq.backend.auth.repository.RefreshTokenRepository;
import com.eventiq.backend.common.exception.UnauthorizedException;
import com.eventiq.backend.config.JwtProperties;
import com.eventiq.backend.user.entity.User;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues and rotates refresh tokens. The raw token is a 256-bit random value
 * returned to the client exactly once; only its SHA-256 hash is persisted
 * (Section 3), so a database compromise alone does not yield usable tokens.
 *
 * Rotation with reuse detection: each refresh consumes the presented token
 * (marks it revoked) and issues a new one linked via {@code replacedBy}. If
 * a token that is already revoked is ever presented again, that's a strong
 * signal it was stolen and already used by someone else — the response is
 * to revoke every active token for that user, forcing re-authentication
 * everywhere, rather than quietly honoring the request.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties jwtProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public IssuedRefreshToken issue(User user, String ipAddress, String userAgent) {
        String rawToken = generateRawToken();
        RefreshToken entity = new RefreshToken();
        entity.setUser(user);
        entity.setTokenHash(hash(rawToken));
        entity.setIssuedAt(Instant.now());
        entity.setExpiresAt(Instant.now().plus(jwtProperties.getRefreshTokenTtlDays(), ChronoUnit.DAYS));
        entity.setIpAddress(ipAddress);
        entity.setUserAgent(truncate(userAgent, 255));

        RefreshToken saved = refreshTokenRepository.save(entity);
        return new IssuedRefreshToken(rawToken, saved);
    }

    /**
     * Validates a presented raw refresh token and, if valid, rotates it:
     * revokes the old row and issues + returns a new one.
     *
     * @throws UnauthorizedException if the token is unknown, expired, or
     *         (with the reuse-detection side effect described above) already revoked
     */
    @Transactional
    public IssuedRefreshToken rotate(String rawToken, String ipAddress, String userAgent) {
        String tokenHash = hash(rawToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("INVALID_REFRESH_TOKEN", "Refresh token is invalid"));

        if (existing.isRevoked()) {
            log.warn("Refresh token reuse detected for user {} — revoking all active sessions", existing.getUser().getId());
            refreshTokenRepository.revokeAllActiveForUser(existing.getUser().getId(), Instant.now());
            throw new UnauthorizedException("REFRESH_TOKEN_REUSED",
                    "This refresh token has already been used. All sessions have been revoked for your security — please log in again.");
        }

        if (existing.isExpired()) {
            throw new UnauthorizedException("REFRESH_TOKEN_EXPIRED", "Refresh token has expired");
        }

        existing.setRevokedAt(Instant.now());
        IssuedRefreshToken next = issue(existing.getUser(), ipAddress, userAgent);
        existing.setReplacedBy(next.entity());
        refreshTokenRepository.save(existing);

        return next;
    }

    @Transactional
    public void revoke(String rawToken) {
        String tokenHash = hash(rawToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(t -> {
            t.setRevokedAt(Instant.now());
            refreshTokenRepository.save(t);
        });
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashed);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed available on every JVM; this can't actually happen.
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    public record IssuedRefreshToken(String rawToken, RefreshToken entity) {
    }
}
