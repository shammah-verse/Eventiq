package com.eventiq.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.eventiq.backend.AbstractIntegrationTest;
import com.eventiq.backend.auth.dto.LoginRequest;
import com.eventiq.backend.auth.dto.RefreshRequest;
import com.eventiq.backend.auth.dto.RegisterRequest;
import com.eventiq.backend.auth.dto.TokenResponse;
import com.eventiq.backend.rbac.entity.RoleName;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class AuthFlowIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void registerThenLoginThenRefresh_issuesWorkingTokenPair() {
        RegisterRequest register = new RegisterRequest(
                "referrer1@example.com", null, "correct-horse-battery-staple", Set.of(RoleName.REFERRER));
        ResponseEntity<TokenResponse> registerResponse =
                restTemplate.postForEntity("/api/v1/auth/register", register, TokenResponse.class);

        assertThat(registerResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(registerResponse.getBody()).isNotNull();
        assertThat(registerResponse.getBody().accessToken()).isNotBlank();
        assertThat(registerResponse.getBody().refreshToken()).isNotBlank();

        LoginRequest login = new LoginRequest("referrer1@example.com", "correct-horse-battery-staple");
        ResponseEntity<TokenResponse> loginResponse =
                restTemplate.postForEntity("/api/v1/auth/login", login, TokenResponse.class);
        assertThat(loginResponse.getStatusCode()).isEqualTo(HttpStatus.OK);

        String firstRefreshToken = loginResponse.getBody().refreshToken();
        ResponseEntity<TokenResponse> refreshResponse = restTemplate.postForEntity(
                "/api/v1/auth/refresh", new RefreshRequest(firstRefreshToken), TokenResponse.class);

        assertThat(refreshResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(refreshResponse.getBody().refreshToken()).isNotEqualTo(firstRefreshToken);
    }

    @Test
    void reusingARotatedRefreshToken_revokesAllSessionsForThatUser() {
        RegisterRequest register = new RegisterRequest(
                "referrer2@example.com", null, "correct-horse-battery-staple", Set.of(RoleName.REFERRER));
        TokenResponse initial = restTemplate.postForEntity(
                "/api/v1/auth/register", register, TokenResponse.class).getBody();

        // First use rotates the token — this should succeed.
        ResponseEntity<TokenResponse> firstRefresh = restTemplate.postForEntity(
                "/api/v1/auth/refresh", new RefreshRequest(initial.refreshToken()), TokenResponse.class);
        assertThat(firstRefresh.getStatusCode()).isEqualTo(HttpStatus.OK);

        // Reusing the now-revoked original token must be rejected, not silently honored.
        ResponseEntity<String> secondUseOfSameToken = restTemplate.postForEntity(
                "/api/v1/auth/refresh", new RefreshRequest(initial.refreshToken()), String.class);
        assertThat(secondUseOfSameToken.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // The theft-response side effect (revoke everything) means even the
        // legitimately-rotated token from firstRefresh must now be dead too.
        ResponseEntity<String> rotatedTokenAfterTheftResponse = restTemplate.postForEntity(
                "/api/v1/auth/refresh", new RefreshRequest(firstRefresh.getBody().refreshToken()), String.class);
        assertThat(rotatedTokenAfterTheftResponse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void register_rejectsSelfAssignedAdminRole() {
        RegisterRequest register = new RegisterRequest(
                "wannabe-admin@example.com", null, "correct-horse-battery-staple", Set.of(RoleName.ADMIN));
        ResponseEntity<String> response =
                restTemplate.postForEntity("/api/v1/auth/register", register, String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
