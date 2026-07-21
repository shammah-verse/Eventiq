package com.eventiq.backend.audit;

import static org.assertj.core.api.Assertions.assertThat;

import com.eventiq.backend.AbstractIntegrationTest;
import com.eventiq.backend.audit.repository.AuditLogRepository;
import com.eventiq.backend.auth.dto.RegisterRequest;
import com.eventiq.backend.auth.dto.TokenResponse;
import com.eventiq.backend.rbac.entity.RoleName;
import com.eventiq.backend.wallet.entity.WithdrawalRequest;
import com.eventiq.backend.wallet.service.WalletService;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.domain.PageRequest;

/**
 * Verifies Section 3's audit requirement actually holds for one of the
 * highest-value cases: approving a withdrawal (money movement + admin
 * action, the exact intersection Section 3 calls out) writes a queryable
 * AuditLog entry with the actor and before/after state.
 */
class WithdrawalAuditTrailIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;
    @Autowired
    private WalletService walletService;
    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void approvingAWithdrawal_writesAnAuditLogEntry() {
        TokenResponse referrerTokens = register("audit-referrer@example.com", RoleName.REFERRER);
        UUID referrerId = extractUserId(referrerTokens);

        // Credit the wallet directly (bypassing the full lead-unlock flow,
        // which is exercised elsewhere) so there's a balance to withdraw.
        walletService.credit(referrerId, BigDecimal.valueOf(1000), "TEST_SETUP", UUID.randomUUID(), "test credit");

        WithdrawalRequest withdrawal = walletService.requestWithdrawal(referrerId, BigDecimal.valueOf(500), "+254700000000");

        TokenResponse adminTokens = register("audit-admin@example.com", RoleName.REFERRER);
        UUID adminId = extractUserId(adminTokens);
        // WALLET_WITHDRAW_APPROVE is an ADMIN/SUPER_ADMIN permission; call
        // the service directly since this test isn't about the HTTP auth
        // layer (already covered elsewhere) — it's about the audit write.
        walletService.approveWithdrawal(withdrawal.getId(), adminId);

        var auditPage = auditLogRepository.findWithCursor(
                "WITHDRAWAL_REQUEST", withdrawal.getId(), null, null, PageRequest.of(0, 10));

        assertThat(auditPage).isNotEmpty();
        var entry = auditPage.get(0);
        assertThat(entry.getAction()).isEqualTo("WITHDRAWAL_APPROVED");
        assertThat(entry.getActorId()).isEqualTo(adminId);
        assertThat(entry.getBeforeState()).containsEntry("status", "PENDING");
        assertThat(entry.getAfterState()).containsEntry("status", "APPROVED");
    }

    private TokenResponse register(String email, RoleName role) {
        var request = new RegisterRequest(email, null, "correct-horse-battery-staple", Set.of(role));
        return restTemplate.postForEntity("/api/v1/auth/register", request, TokenResponse.class).getBody();
    }

    private UUID extractUserId(TokenResponse tokens) {
        String[] parts = tokens.accessToken().split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
        String sub = payload.replaceAll(".*\"sub\":\"([a-f0-9\\-]+)\".*", "$1");
        return UUID.fromString(sub);
    }
}
