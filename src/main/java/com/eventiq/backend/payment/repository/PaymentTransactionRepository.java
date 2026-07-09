package com.eventiq.backend.payment.repository;

import com.eventiq.backend.payment.entity.PaymentTransaction;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, UUID> {

    Optional<PaymentTransaction> findByCheckoutRequestId(String checkoutRequestId);
}
