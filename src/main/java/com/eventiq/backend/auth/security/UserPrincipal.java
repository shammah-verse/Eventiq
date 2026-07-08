package com.eventiq.backend.auth.security;

import com.eventiq.backend.rbac.entity.Permission;
import com.eventiq.backend.rbac.entity.Role;
import com.eventiq.backend.user.entity.User;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Adapts the {@link User} JPA entity to Spring Security's {@link UserDetails}
 * without making the entity itself implement a security-framework interface
 * — keeps the persistence model decoupled from the security layer.
 *
 * Grants two kinds of authorities:
 *  - permission names as-is (e.g. "LEAD_UNLOCK"), for
 *    {@code @PreAuthorize("hasAuthority('LEAD_UNLOCK')")} checks, per
 *    Section 3's permission-based model;
 *  - role names prefixed with "ROLE_" (e.g. "ROLE_ADMIN"), for the rarer
 *    case where a coarse {@code hasRole(...)} check is genuinely simpler
 *    than enumerating permissions.
 */
public final class UserPrincipal implements UserDetails {

    private final UUID id;
    private final String email;
    private final String passwordHash;
    private final boolean enabled;
    private final Set<GrantedAuthority> authorities;

    private UserPrincipal(UUID id, String email, String passwordHash, boolean enabled, Set<GrantedAuthority> authorities) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
        this.authorities = authorities;
    }

    public static UserPrincipal from(User user) {
        Set<GrantedAuthority> authorities = user.getRoles().stream()
                .flatMap(UserPrincipal::authoritiesForRole)
                .collect(Collectors.toUnmodifiableSet());
        return new UserPrincipal(user.getId(), user.getEmail(), user.getPasswordHash(), user.isActive(), authorities);
    }

    private static Stream<GrantedAuthority> authoritiesForRole(Role role) {
        Stream<GrantedAuthority> roleAuthority = Stream.of(new SimpleGrantedAuthority("ROLE_" + role.getName()));
        Stream<GrantedAuthority> permissionAuthorities = role.getPermissions().stream()
                .map(Permission::getName)
                .map(SimpleGrantedAuthority::new);
        return Stream.concat(roleAuthority, permissionAuthorities);
    }

    public UUID getId() {
        return id;
    }

    @Override
    public Set<GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
