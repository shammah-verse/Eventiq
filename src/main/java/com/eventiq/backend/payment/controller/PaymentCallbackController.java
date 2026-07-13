package com.eventiq.backend.payment.controller;

import com.eventiq.backend.payment.config.DarajaProperties;
import com.eventiq.backend.payment.service.PaymentService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public (unauthenticated — no JWT) endpoints Safaricom's Daraja platform
 * POSTs callbacks to. Protected instead by an unguessable token embedded in
 * the URL path itself (see {@link DarajaProperties#getCallbackToken()}'s
 * Javadoc for why a path token rather than a header/signature check).
 *
 * Always returns 200 with Daraja's expected acknowledgement shape,
 * regardless of internal processing outcome — Daraja retries on anything
 * other than a 200, and this project wants full control over retry
 * semantics inside {@code PaymentService} (which already handles
 * idempotency and terminal-state checks) rather than accidentally
 * triggering Daraja's own retry storm on top of that.
 */
@RestController
@RequestMapping("/api/v1/payments/mpesa")
@RequiredArgsConstructor
@Tag(name = "Payment Callbacks", description = "Daraja (M-Pesa) webhook endpoints")
public class PaymentCallbackController {

    private static final Logger log = LoggerFactory.getLogger(PaymentCallbackController.class);

    private final PaymentService paymentService;
    private final DarajaProperties darajaProperties;

    @PostMapping("/stk-callback/{token}")
    @Operation(summary = "Daraja STK Push result callback")
    public ResponseEntity<AckResponse> stkCallback(@PathVariable String token, @RequestBody JsonNode payload) {
        if (!isValidToken(token)) {
            log.warn("Rejected STK callback with invalid token");
            return ResponseEntity.ok(AckResponse.ACCEPTED); // Ack anyway — never leak validity via status code.
        }
        try {
            paymentService.handleStkCallback(payload);
        } catch (RuntimeException e) {
            log.error("Error processing STK callback", e);
        }
        return ResponseEntity.ok(AckResponse.ACCEPTED);
    }

    @PostMapping("/b2c-result/{token}")
    @Operation(summary = "Daraja B2C payout result callback")
    public ResponseEntity<AckResponse> b2cResult(@PathVariable String token, @RequestBody JsonNode payload) {
        if (!isValidToken(token)) {
            log.warn("Rejected B2C result callback with invalid token");
            return ResponseEntity.ok(AckResponse.ACCEPTED);
        }
        try {
            paymentService.handleB2cResultCallback(payload);
        } catch (RuntimeException e) {
            log.error("Error processing B2C result callback", e);
        }
        return ResponseEntity.ok(AckResponse.ACCEPTED);
    }

    @PostMapping("/b2c-timeout/{token}")
    @Operation(summary = "Daraja B2C queue timeout callback")
    public ResponseEntity<AckResponse> b2cTimeout(@PathVariable String token, @RequestBody JsonNode payload) {
        // A timeout means Daraja couldn't tell us the outcome in time —
        // logged for ops visibility. The withdrawal stays PROCESSING; an
        // admin can inspect and manually resolve it. Not auto-failed here,
        // since a timeout is genuinely ambiguous (the transfer may still
        // have succeeded on Safaricom's side) and guessing wrong risks
        // either a double-payout or an incorrectly reversed credit.
        if (isValidToken(token)) {
            log.warn("B2C payout queue timeout: {}", payload);
        }
        return ResponseEntity.ok(AckResponse.ACCEPTED);
    }

    private boolean isValidToken(String token) {
        String expected = darajaProperties.getCallbackToken();
        return expected != null && expected.equals(token);
    }

    public record AckResponse(String ResultCode, String ResultDesc) {
        static final AckResponse ACCEPTED = new AckResponse("0", "Accepted");
    }
}
