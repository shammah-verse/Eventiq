package com.eventiq.backend.auth.security;

import com.eventiq.backend.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;

/**
 * Issues and validates short-lived JWT access tokens (Section 3: ~15 min
 * TTL). Refresh tokens are handled separately in {@code auth.service} —
 * they are opaque, stored hashed in Postgres, and rotated on use, not JWTs,
 * so they can be individually revoked without needing a blacklist for every
 * refresh (only access tokens need the Redis blacklist, since they can't be
 * revoked by deleting a DB row before they naturally expire).
 */
@Service
public class JwtService {

    private static final String CLAIM_AUTHORITIES = "authorities";
    private static final String CLAIM_JTI = "jti";

    private final JwtProperties jwtProperties;
    private final Key signingKey;

    public JwtService(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
        this.signingKey = Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String issueAccessToken(UserPrincipal principal) {
        Instant now = Instant.now();
        Instant expiry = now.plus(jwtProperties.getAccessTokenTtlMinutes(), ChronoUnit.MINUTES);
        List<String> authorities = principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(principal.getId().toString())
                .issuer(jwtProperties.getIssuer())
                .claim("email", principal.getUsername())
                .claim(CLAIM_AUTHORITIES, authorities)
                .issuedAt(java.util.Date.from(now))
                .expiration(java.util.Date.from(expiry))
                .signWith(signingKey)
                .compact();
    }

    public Claims parseAndValidate(String token) throws JwtException {
        return Jwts.parser()
                .verifyWith((javax.crypto.SecretKey) signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public UUID extractUserId(Claims claims) {
        return UUID.fromString(claims.getSubject());
    }

    public String extractTokenId(Claims claims) {
        return claims.get(CLAIM_JTI, String.class) != null ? claims.get(CLAIM_JTI, String.class) : claims.getId();
    }

    @SuppressWarnings("unchecked")
    public Set<SimpleGrantedAuthority> extractAuthorities(Claims claims) {
        List<String> raw = claims.get(CLAIM_AUTHORITIES, List.class);
        if (raw == null) {
            return Set.of();
        }
        return raw.stream().map(SimpleGrantedAuthority::new).collect(Collectors.toUnmodifiableSet());
    }

    public boolean isExpired(Claims claims) {
        return claims.getExpiration().before(java.util.Date.from(Instant.now()));
    }

    /** Thrown by callers that catch {@link ExpiredJwtException} specifically to distinguish "expired" from "malformed/tampered". */
    public static boolean isExpiredException(JwtException ex) {
        return ex instanceof ExpiredJwtException;
    }
}
