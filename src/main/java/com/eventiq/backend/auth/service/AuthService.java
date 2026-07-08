package com.eventiq.backend.auth.service;

import com.eventiq.backend.auth.dto.LoginRequest;
import com.eventiq.backend.auth.dto.RegisterRequest;
import com.eventiq.backend.auth.dto.TokenResponse;
import com.eventiq.backend.auth.security.JwtService;
import com.eventiq.backend.auth.security.TokenBlacklistService;
import com.eventiq.backend.auth.security.UserPrincipal;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ForbiddenException;
import com.eventiq.backend.common.exception.UnauthorizedException;
import com.eventiq.backend.config.JwtProperties;
import com.eventiq.backend.rbac.entity.Role;
import com.eventiq.backend.rbac.entity.RoleName;
import com.eventiq.backend.rbac.repository.RoleRepository;
import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.user.entity.UserStatus;
import com.eventiq.backend.user.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /**
     * Roles a user may request for themselves at self-registration. ADMIN
     * and SUPER_ADMIN are deliberately excluded — those are granted only by
     * an existing admin through a future admin/ endpoint, never through this
     * public endpoint, regardless of what a client sends.
     */
    private static final Set<RoleName> SELF_ASSIGNABLE_ROLES = EnumSet.of(
            RoleName.VENDOR, RoleName.REFERRER, RoleName.HOST);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final RefreshTokenService refreshTokenService;
    private final TokenBlacklistService tokenBlacklistService;

    @Transactional
    public TokenResponse register(RegisterRequest request, String ipAddress, String userAgent) {
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ConflictException("EMAIL_ALREADY_REGISTERED", "An account with this email already exists");
        }
        if (request.phone() != null && userRepository.existsByPhone(request.phone())) {
            throw new ConflictException("PHONE_ALREADY_REGISTERED", "An account with this phone number already exists");
        }

        Set<RoleName> invalidRoles = request.requestedRoles().stream()
                .filter(r -> !SELF_ASSIGNABLE_ROLES.contains(r))
                .collect(Collectors.toSet());
        if (!invalidRoles.isEmpty()) {
            throw new ForbiddenException("ROLE_NOT_SELF_ASSIGNABLE",
                    "The following roles cannot be self-assigned: " + invalidRoles);
        }

        User user = new User();
        user.setEmail(request.email().toLowerCase());
        user.setPhone(request.phone());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setStatus(UserStatus.ACTIVE);
        user.setRoles(resolveRoles(request.requestedRoles()));

        User saved = userRepository.save(user);
        log.info("Registered new user {} with roles {}", saved.getId(), request.requestedRoles());

        return issueTokenPair(saved, ipAddress, userAgent);
    }

    @Transactional
    public TokenResponse login(LoginRequest request, String ipAddress, String userAgent) {
        // Delegates to Spring Security's AuthenticationManager (DaoAuthenticationProvider),
        // which uses EventiqUserDetailsService + BCryptPasswordEncoder and throws
        // BadCredentialsException on mismatch — mapped centrally by GlobalExceptionHandler
        // to a generic "invalid credentials" response that never confirms whether the
        // email exists.
        var authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email().toLowerCase(), request.password()));

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password"));

        if (!user.isActive()) {
            throw new ForbiddenException("ACCOUNT_NOT_ACTIVE", "This account is " + user.getStatus().name().toLowerCase());
        }

        return issueTokenPair(user, ipAddress, userAgent);
    }

    @Transactional
    public TokenResponse refresh(String rawRefreshToken, String ipAddress, String userAgent) {
        RefreshTokenService.IssuedRefreshToken rotated = refreshTokenService.rotate(rawRefreshToken, ipAddress, userAgent);
        User user = rotated.entity().getUser();

        if (!user.isActive()) {
            throw new ForbiddenException("ACCOUNT_NOT_ACTIVE", "This account is " + user.getStatus().name().toLowerCase());
        }

        String accessToken = jwtService.issueAccessToken(UserPrincipal.from(user));
        return new TokenResponse(accessToken, rotated.rawToken(), jwtProperties.getAccessTokenTtlMinutes() * 60L);
    }

    @Transactional
    public void logout(String accessToken, String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenService.revoke(rawRefreshToken);
        }
        if (accessToken != null && !accessToken.isBlank()) {
            try {
                Claims claims = jwtService.parseAndValidate(accessToken);
                String jti = jwtService.extractTokenId(claims);
                tokenBlacklistService.blacklist(jti, claims.getExpiration().toInstant());
            } catch (JwtException ignored) {
                // Already invalid/expired — nothing to blacklist.
            }
        }
    }

    private TokenResponse issueTokenPair(User user, String ipAddress, String userAgent) {
        String accessToken = jwtService.issueAccessToken(UserPrincipal.from(user));
        RefreshTokenService.IssuedRefreshToken refreshToken = refreshTokenService.issue(user, ipAddress, userAgent);
        return new TokenResponse(accessToken, refreshToken.rawToken(), jwtProperties.getAccessTokenTtlMinutes() * 60L);
    }

    private Set<Role> resolveRoles(Set<RoleName> roleNames) {
        Set<Role> roles = new HashSet<>();
        for (RoleName name : roleNames) {
            Role role = roleRepository.findByName(name)
                    .orElseThrow(() -> new IllegalStateException(
                            "Role " + name + " is missing from the database — check Flyway seed migration"));
            roles.add(role);
        }
        return roles;
    }
}
