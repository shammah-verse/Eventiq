package com.eventiq.backend.auth.security;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * A simple Redis-backed fixed-window rate limiter: {@code INCR} a per-key
 * counter and set its expiry on first increment. Deliberately not using a
 * sliding-window or token-bucket algorithm — for auth endpoints (Section 3:
 * "Redis-backed rate limiter on auth endpoints ... and on lead-unlock
 * attempts"), a fixed window is simple to reason about, easy to verify
 * correct, and the boundary-burst edge case it allows (up to 2x capacity
 * across a window boundary) is an acceptable tradeoff for this use case —
 * it is not a precision rate limit, just abuse prevention.
 */
@Component
@RequiredArgsConstructor
public class RedisRateLimiter {

    private final StringRedisTemplate redisTemplate;

    /**
     * @return true if the request identified by {@code key} is allowed under
     *         the given capacity within the given window; false if the
     *         caller has exceeded capacity and should be rejected.
     */
    public boolean tryConsume(String key, int capacity, Duration window) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count == null) {
            // Redis unreachable — fail open rather than locking every user
            // out of auth endpoints because the cache is down. This is a
            // deliberate availability-over-strictness tradeoff for a
            // secondary defense layer (BCrypt cost + account lockout logic
            // would be the primary defense in a future iteration).
            return true;
        }
        if (count == 1L) {
            redisTemplate.expire(key, window);
        }
        return count <= capacity;
    }
}
