package com.eventiq.backend.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.eventiq.backend.config.JwtProperties;
import com.eventiq.backend.rbac.entity.Permission;
import com.eventiq.backend.rbac.entity.Role;
import com.eventiq.backend.user.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class JwtServiceTest {

    private JwtService jwtService;
    private UUID userId;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("unit-test-signing-key-must-be-at-least-32-bytes-long-abc123");
        properties.setAccessTokenTtlMinutes(15);
        properties.setIssuer("eventiq-test");
        jwtService = new JwtService(properties);
        userId = UUID.randomUUID();
    }

    @Test
    void issueAccessToken_producesTokenThatParsesBackToSameUserAndAuthorities() {
        UserPrincipal principal = principalWith(userId, "VENDOR", Set.of("LEAD_UNLOCK"));

        String token = jwtService.issueAccessToken(principal);
        Claims claims = jwtService.parseAndValidate(token);

        assertThat(jwtService.extractUserId(claims)).isEqualTo(userId);
        assertThat(jwtService.extractAuthorities(claims))
                .extracting(SimpleGrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("LEAD_UNLOCK", "ROLE_VENDOR");
    }

    @Test
    void parseAndValidate_rejectsTokenSignedWithADifferentKey() {
        UserPrincipal principal = principalWith(userId, "REFERRER", Set.of());
        String token = jwtService.issueAccessToken(principal);

        JwtProperties otherProperties = new JwtProperties();
        otherProperties.setSecret("a-completely-different-signing-key-32-bytes-minimum-xyz");
        JwtService otherService = new JwtService(otherProperties);

        assertThatThrownBy(() -> otherService.parseAndValidate(token))
                .isInstanceOf(JwtException.class);
    }

    /**
     * Builds a UserPrincipal with a fixed id via the JPA base entity's
     * Lombok-generated setId (normally only JPA itself calls this, on
     * persist) so the test can assert against a known, stable id instead of
     * a generated one.
     */
    private UserPrincipal principalWith(UUID id, String roleName, Set<String> permissionNames) {
        User user = new User();
        user.setId(id);
        user.setEmail("test@example.com");
        user.setPasswordHash("irrelevant-for-this-test");

        Role role = new Role(roleName);
        Set<Permission> permissions = permissionNames.stream()
                .map(name -> {
                    Permission p = new Permission();
                    p.setName(name);
                    return p;
                })
                .collect(Collectors.toSet());
        role.setPermissions(permissions);
        user.setRoles(Set.of(role));

        return UserPrincipal.from(user);
    }
}
