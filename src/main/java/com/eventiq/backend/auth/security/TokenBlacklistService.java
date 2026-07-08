package com.eventiq.backend.auth.security;

import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis-backed blacklist for revoked access tokens (Section 3). Access
 * tokens are short-lived JWTs that can't be invalidated by deleting a DB
 * row, so logout / forced revocation works by blacklisting the token's
 * {@code jti} until its natural expiry — after which Redis evicts the key
 * automatically and the blacklist never grows unbounded.
 */
@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    private static final String KEY_PREFIX = "auth:blacklist:";

    private final StringRedisTemplate redisTemplate;

    /**
     * Blacklists a token's jti until the given expiry instant. If expiry is
     * already in the past, this is a no-op (the token is expired anyway and
     * would be rejected on that basis).
     */
    public void blacklist(String jti, Instant expiresAt) {
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        redisTemplate.opsForValue().set(KEY_PREFIX + jti, "revoked", ttl);
    }

    public boolean isBlacklisted(String jti) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(KEY_PREFIX + jti));
    }
}
