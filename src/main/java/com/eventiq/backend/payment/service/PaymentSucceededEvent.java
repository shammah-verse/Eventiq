package com.eventiq.backend.payment.service;

import com.eventiq.backend.payment.entity.PaymentPurpose;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Published after a Daraja callback is processed and confirmed successful.
 * This is the seam that breaks what would otherwise be a circular
 * dependency between payment/ and lead/: lead/ calls into payment/ directly
 * to *initiate* a payment (one-directional, allowed), but payment/ never
 * calls back into lead/ directly to report the outcome — it publishes this
 * event instead, and lead/ (or any other future listener) reacts to it.
 * payment/ has zero compile-time knowledge that lead/ exists.
 */
public record PaymentSucceededEvent(
        PaymentPurpose purpose,
        UUID referenceId,
        UUID paymentTransactionId,
        BigDecimal amount,
        String darajaReceiptNumber
) {
}
