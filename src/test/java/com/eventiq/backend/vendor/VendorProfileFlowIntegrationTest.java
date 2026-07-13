package com.eventiq.backend.vendor;

import static org.assertj.core.api.Assertions.assertThat;

import com.eventiq.backend.AbstractIntegrationTest;
import com.eventiq.backend.auth.dto.RegisterRequest;
import com.eventiq.backend.auth.dto.TokenResponse;
import com.eventiq.backend.event.dto.EventTypeResponse;
import com.eventiq.backend.rbac.entity.RoleName;
import com.eventiq.backend.vendor.dto.VendorProfileRequest;
import com.eventiq.backend.vendor.dto.VendorProfileResponse;
import com.eventiq.backend.vendor.entity.VendorCategory;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class VendorProfileFlowIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void vendorCanCreateProfileAndPackage_referrerCannot() {
        TokenResponse vendorTokens = registerAs("vendor1@example.com", RoleName.VENDOR);
        TokenResponse referrerTokens = registerAs("referrer3@example.com", RoleName.REFERRER);

        VendorProfileRequest profileRequest = new VendorProfileRequest(
                "Acme Catering", Set.of(VendorCategory.CATERING), "We cater everything", "Nairobi", null, null, 50);

        ResponseEntity<VendorProfileResponse> createResponse = restTemplate.exchange(
                "/api/v1/vendors/me", HttpMethod.POST,
                new HttpEntity<>(profileRequest, bearer(vendorTokens)), VendorProfileResponse.class);

        assertThat(createResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createResponse.getBody()).isNotNull();
        assertThat(createResponse.getBody().verificationStatus()).isEqualTo("PENDING");
        assertThat(createResponse.getBody().categories()).containsExactly("CATERING");

        // A referrer (no VENDOR role) must not be able to create a vendor profile.
        ResponseEntity<String> forbiddenResponse = restTemplate.exchange(
                "/api/v1/vendors/me", HttpMethod.POST,
                new HttpEntity<>(profileRequest, bearer(referrerTokens)), String.class);
        assertThat(forbiddenResponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // Creating a second profile for the same vendor account must be rejected.
        ResponseEntity<String> duplicateResponse = restTemplate.exchange(
                "/api/v1/vendors/me", HttpMethod.POST,
                new HttpEntity<>(profileRequest, bearer(vendorTokens)), String.class);
        assertThat(duplicateResponse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void referrerCanSubmitLeadAgainstASeededEventType() {
        TokenResponse referrerTokens = registerAs("referrer4@example.com", RoleName.REFERRER);

        ResponseEntity<EventTypeResponse[]> eventTypesResponse =
                restTemplate.getForEntity("/api/v1/event-types", EventTypeResponse[].class);
        assertThat(eventTypesResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(eventTypesResponse.getBody()).isNotEmpty();

        var weddingType = List.of(eventTypesResponse.getBody()).stream()
                .filter(t -> t.name().equals("Wedding"))
                .findFirst()
                .orElseThrow();

        var referralRequest = new com.eventiq.backend.event.dto.EventCreateRequest(
                weddingType.id(), "Jane Host", "+254700000000", "jane@example.com",
                "Nairobi", null, null, null, null, java.time.LocalDate.now().plusMonths(2),
                Set.of("Catering", "Photography"), "Outdoor venue preferred");

        ResponseEntity<com.eventiq.backend.event.dto.EventResponse> submitResponse = restTemplate.exchange(
                "/api/v1/referrals", HttpMethod.POST,
                new HttpEntity<>(referralRequest, bearer(referrerTokens)),
                com.eventiq.backend.event.dto.EventResponse.class);

        assertThat(submitResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(submitResponse.getBody()).isNotNull();
        // Owner view: contact details must be visible to the submitting referrer.
        assertThat(submitResponse.getBody().hostPhone()).isEqualTo("+254700000000");

        ResponseEntity<String> mineResponse = restTemplate.exchange(
                "/api/v1/referrals/mine", HttpMethod.GET,
                new HttpEntity<>(bearer(referrerTokens)), String.class);
        assertThat(mineResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(mineResponse.getBody()).contains("Jane Host");
    }

    private TokenResponse registerAs(String email, RoleName role) {
        var request = new RegisterRequest(email, null, "correct-horse-battery-staple", Set.of(role));
        return restTemplate.postForEntity("/api/v1/auth/register", request, TokenResponse.class).getBody();
    }

    private HttpHeaders bearer(TokenResponse tokens) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokens.accessToken());
        return headers;
    }
}
