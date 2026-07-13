package com.eventiq.backend.messaging.repository;

import com.eventiq.backend.messaging.entity.Conversation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByLeadIdAndVendorUserId(UUID leadId, UUID vendorUserId);

    List<Conversation> findByReferrerIdOrVendorUserIdOrderByCreatedAtDesc(UUID referrerId, UUID vendorUserId);
}
