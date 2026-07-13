package com.eventiq.backend.payment.service;

import com.eventiq.backend.payment.entity.PaymentPurpose;
import java.util.UUID;

/** See {@link PaymentSucceededEvent}'s Javadoc for why this is an event rather than a direct call. */
public record PaymentFailedEvent(
        PaymentPurpose purpose,
        UUID referenceId,
        UUID paymentTransactionId,
        String reason
) {
}
