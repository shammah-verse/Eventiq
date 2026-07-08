package com.eventiq.backend.config;

import com.eventiq.backend.auth.security.RedisRateLimiter;
import com.eventiq.backend.common.dto.ApiErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Applies a per-IP, per-endpoint rate limit to the auth endpoints (Section
 * 3: "Redis-backed rate limiter on auth endpoints (login, OTP, password
 * reset)"). Ordered to run before Spring Security's FilterChainProxy
 * (registered at order -100) so abusive traffic never reaches the
 * authentication provider and never triggers BCrypt's deliberately
 * expensive hashing.
 *
 * Note: this throttles by client IP, which is imperfect behind shared
 * NAT/proxies. A future iteration should add a secondary per-account lockout
 * (e.g. exponential backoff after N failed logins for a given email) — IP
 * throttling alone is a coarse first line of defense, not a complete one.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@RequiredArgsConstructor
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final String AUTH_PATH_PREFIX = "/api/v1/auth/";

    private final RedisRateLimiter rateLimiter;
    private final RateLimitProperties rateLimitProperties;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();

        if (!path.startsWith(AUTH_PATH_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = "ratelimit:auth:" + clientIp(request) + ":" + path;
        boolean allowed = rateLimiter.tryConsume(
                key, rateLimitProperties.getCapacity(), Duration.ofSeconds(rateLimitProperties.getWindowSeconds()));

        if (!allowed) {
            writeTooManyRequests(response, path);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void writeTooManyRequests(HttpServletResponse response, String path) throws IOException {
        response.setStatus(HttpServletResponse.SC_TOO_MANY_REQUESTS);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiErrorResponse body = ApiErrorResponse.of(
                "RATE_LIMIT_EXCEEDED", "Too many requests. Please try again shortly.", path);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }

    private String clientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
