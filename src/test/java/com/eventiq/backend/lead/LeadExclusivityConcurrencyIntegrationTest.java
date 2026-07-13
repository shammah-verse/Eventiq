package com.eventiq.backend.lead;

import static org.assertj.core.api.Assertions.assertThat;

import com.eventiq.backend.AbstractIntegrationTest;
import com.eventiq.backend.auth.dto.RegisterRequest;
import com.eventiq.backend.auth.dto.TokenResponse;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.event.dto.EventCreateRequest;
import com.eventiq.backend.event.entity.EventType;
import com.eventiq.backend.event.repository.EventTypeRepository;
import com.eventiq.backend.lead.entity.Lead;
import com.eventiq.backend.lead.entity.LeadStatus;
import com.eventiq.backend.lead.repository.LeadRepository;
import com.eventiq.backend.lead.service.LeadLockService;
import com.eventiq.backend.rbac.entity.RoleName;
import com.eventiq.backend.referral.service.ReferralSubmissionService;
import com.eventiq.backend.vendor.dto.VendorProfileRequest;
import com.eventiq.backend.vendor.entity.VendorCategory;
import com.eventiq.backend.vendor.entity.VerificationStatus;
import com.eventiq.backend.vendor.repository.VendorProfileRepository;
import com.eventiq.backend.vendor.service.VendorProfileService;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;

/**
 * The single highest-value test in this codebase: proves that when N
 * vendors race to unlock the same lead simultaneously, exactly one wins and
 * every other gets a clean LEAD_ALREADY_LOCKED rejection — never zero
 * winners, never more than one. This is Section 5.1's central requirement,
 * verified against a real Postgres instance (via Testcontainers) so the
 * actual SELECT ... FOR UPDATE behavior is exercised, not a mock of it.
 */
class LeadExclusivityConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;
    @Autowired
    private LeadLockService leadLockService;
    @Autowired
    private LeadRepository leadRepository;
    @Autowired
    private VendorProfileService vendorProfileService;
    @Autowired
    private VendorProfileRepository vendorProfileRepository;
    @Autowired
    private EventTypeRepository eventTypeRepository;
    @Autowired
    private ReferralSubmissionService referralSubmissionService;

    @Test
    void concurrentLockAttempts_exactlyOneVendorWins() throws InterruptedException {
        UUID leadId = createOpenLead();
        int vendorCount = 8;
        List<UUID> vendorProfileIds = createVerifiedVendors(vendorCount);

        ExecutorService pool = Executors.newFixedThreadPool(vendorCount);
        CountDownLatch startLine = new CountDownLatch(1);
        CountDownLatch finishLine = new CountDownLatch(vendorCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        for (UUID vendorProfileId : vendorProfileIds) {
            pool.submit(() -> {
                try {
                    startLine.await();
                    leadLockService.lockForPayment(leadId, vendorProfileId);
                    successCount.incrementAndGet();
                } catch (ConflictException e) {
                    rejectedCount.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    finishLine.countDown();
                }
            });
        }

        startLine.countDown(); // release all threads at once to maximize contention
        boolean completed = finishLine.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(completed).as("all lock attempts should finish within the timeout").isTrue();
        assertThat(successCount.get()).as("exactly one vendor should win the lock").isEqualTo(1);
        assertThat(rejectedCount.get()).as("every other vendor should be cleanly rejected").isEqualTo(vendorCount - 1);

        Lead finalState = leadRepository.findById(leadId).orElseThrow();
        assertThat(finalState.getStatus()).isEqualTo(LeadStatus.PENDING_PAYMENT);
        assertThat(vendorProfileIds).contains(finalState.getLockedVendorId());
    }

    @Test
    void releasedLead_canBeLockedByAnotherVendorAfterward() {
        UUID leadId = createOpenLead();
        List<UUID> vendors = createVerifiedVendors(2);

        leadLockService.lockForPayment(leadId, vendors.get(0));
        boolean released = leadLockService.releaseLockIfMatches(leadId, vendors.get(0));
        assertThat(released).isTrue();

        Lead relocked = leadLockService.lockForPayment(leadId, vendors.get(1));
        assertThat(relocked.getLockedVendorId()).isEqualTo(vendors.get(1));
        assertThat(relocked.getStatus()).isEqualTo(LeadStatus.PENDING_PAYMENT);
    }

    private UUID createOpenLead() {
        TokenResponse referrerTokens = register("concurrency-referrer-" + UUID.randomUUID() + "@example.com", RoleName.REFERRER);
        EventType eventType = eventTypeRepository.findByActiveTrueOrderByNameAsc().stream().findFirst().orElseThrow();

        UUID referrerId = extractUserId(referrerTokens);
        var request = new EventCreateRequest(
                eventType.getId(), "Concurrency Test Host", "+254711111111", null,
                "Nairobi", null, null, null, null, LocalDate.now().plusMonths(1),
                Set.of("Catering"), null);

        var event = referralSubmissionService.submit(referrerId, request);
        return leadRepository.findByEventId(event.getId()).orElseThrow().getId();
    }

    private List<UUID> createVerifiedVendors(int count) {
        return java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> {
                    TokenResponse tokens = register("concurrency-vendor-" + i + "-" + UUID.randomUUID() + "@example.com", RoleName.VENDOR);
                    UUID userId = extractUserId(tokens);
                    var profile = vendorProfileService.createProfile(userId, new VendorProfileRequest(
                            "Vendor " + i, Set.of(VendorCategory.CATERING), null, "Nairobi", null, null, null));
                    profile.setVerificationStatus(VerificationStatus.VERIFIED);
                    return vendorProfileRepository.save(profile).getId();
                })
                .toList();
    }

    private TokenResponse register(String email, RoleName role) {
        var request = new RegisterRequest(email, null, "correct-horse-battery-staple", Set.of(role));
        return restTemplate.postForEntity("/api/v1/auth/register", request, TokenResponse.class).getBody();
    }

    /** Test-only convenience: decode the access token's subject rather than adding a "whoami" round trip. */
    private UUID extractUserId(TokenResponse tokens) {
        String[] parts = tokens.accessToken().split("\\.");
        String payload = new String(java.util.Base64.getUrlDecoder().decode(parts[1]));
        String sub = payload.replaceAll(".*\"sub\":\"([a-f0-9\\-]+)\".*", "$1");
        return UUID.fromString(sub);
    }
}
