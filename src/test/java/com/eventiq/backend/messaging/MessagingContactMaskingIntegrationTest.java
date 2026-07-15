package com.eventiq.backend.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.eventiq.backend.AbstractIntegrationTest;
import com.eventiq.backend.auth.dto.RegisterRequest;
import com.eventiq.backend.auth.dto.TokenResponse;
import com.eventiq.backend.event.dto.EventCreateRequest;
import com.eventiq.backend.event.entity.EventType;
import com.eventiq.backend.event.repository.EventTypeRepository;
import com.eventiq.backend.messaging.dto.ConversationResponse;
import com.eventiq.backend.messaging.dto.MessageSendRequest;
import com.eventiq.backend.rbac.entity.RoleName;
import com.eventiq.backend.referral.service.ReferralSubmissionService;
import com.eventiq.backend.lead.repository.LeadRepository;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class MessagingContactMaskingIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;
    @Autowired
    private EventTypeRepository eventTypeRepository;
    @Autowired
    private ReferralSubmissionService referralSubmissionService;
    @Autowired
    private LeadRepository leadRepository;

    @Test
    void messageContainingPhoneNumber_isBlockedBeforeUnlock() {
        TokenResponse referrerTokens = register("messaging-referrer@example.com", RoleName.REFERRER);
        TokenResponse vendorTokens = register("messaging-vendor@example.com", RoleName.VENDOR);

        UUID referrerId = extractUserId(referrerTokens);
        EventType eventType = eventTypeRepository.findByActiveTrueOrderByNameAsc().stream().findFirst().orElseThrow();
        var event = referralSubmissionService.submit(referrerId, new EventCreateRequest(
                eventType.getId(), "Host", "+254700000000", null, "Nairobi", null, null, null, null,
                LocalDate.now().plusMonths(1), Set.of("Catering"), null));
        UUID leadId = leadRepository.findByEventId(event.getId()).orElseThrow().getId();

        ResponseEntity<ConversationResponse> conversationResponse = restTemplate.exchange(
                "/api/v1/leads/" + leadId + "/conversations", HttpMethod.POST,
                new HttpEntity<>(bearer(vendorTokens)), ConversationResponse.class);
        assertThat(conversationResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID conversationId = conversationResponse.getBody().id();

        // A safe, contact-free message should go through.
        ResponseEntity<String> safeMessage = restTemplate.exchange(
                "/api/v1/conversations/" + conversationId + "/messages", HttpMethod.POST,
                new HttpEntity<>(new MessageSendRequest("Is the venue outdoor or indoor?"), bearer(vendorTokens)), String.class);
        assertThat(safeMessage.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // A message containing what looks like a phone number must be blocked pre-unlock.
        ResponseEntity<String> phoneMessage = restTemplate.exchange(
                "/api/v1/conversations/" + conversationId + "/messages", HttpMethod.POST,
                new HttpEntity<>(new MessageSendRequest("Just call me on 0712345678 directly"), bearer(vendorTokens)), String.class);
        assertThat(phoneMessage.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(phoneMessage.getBody()).contains("CONTACT_INFO_BLOCKED");

        // An email address must also be blocked.
        ResponseEntity<String> emailMessage = restTemplate.exchange(
                "/api/v1/conversations/" + conversationId + "/messages", HttpMethod.POST,
                new HttpEntity<>(new MessageSendRequest("Email me at vendor@example.com instead"), bearer(referrerTokens)), String.class);
        assertThat(emailMessage.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private TokenResponse register(String email, RoleName role) {
        var request = new RegisterRequest(email, null, "correct-horse-battery-staple", Set.of(role));
        return restTemplate.postForEntity("/api/v1/auth/register", request, TokenResponse.class).getBody();
    }

    private HttpHeaders bearer(TokenResponse tokens) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokens.accessToken());
        return headers;
    }

    private UUID extractUserId(TokenResponse tokens) {
        String[] parts = tokens.accessToken().split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
        String sub = payload.replaceAll(".*\"sub\":\"([a-f0-9\\-]+)\".*", "$1");
        return UUID.fromString(sub);
    }
}
