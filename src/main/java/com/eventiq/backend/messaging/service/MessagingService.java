package com.eventiq.backend.messaging.service;

import com.eventiq.backend.common.dto.CursorCodec;
import com.eventiq.backend.common.dto.CursorPage;
import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ForbiddenException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.lead.entity.Lead;
import com.eventiq.backend.lead.entity.LeadStatus;
import com.eventiq.backend.lead.service.LeadService;
import com.eventiq.backend.messaging.entity.Conversation;
import com.eventiq.backend.messaging.entity.Message;
import com.eventiq.backend.messaging.repository.ConversationRepository;
import com.eventiq.backend.messaging.repository.MessageRepository;
import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.user.service.UserService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns Lead-scoped conversations between a referrer and a vendor. See
 * {@link ContactLeakDetector} for the pre-unlock content filter this
 * enforces on every message (Section 6).
 */
@Service
@RequiredArgsConstructor
public class MessagingService {

    private static final Logger log = LoggerFactory.getLogger(MessagingService.class);
    private static final int DEFAULT_PAGE_SIZE = 30;
    private static final int MAX_PAGE_SIZE = 100;

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final LeadService leadService;
    private final UserService userService;
    private final com.eventiq.backend.notification.service.NotificationService notificationService;
    private final com.eventiq.backend.fraud.service.FraudCheckService fraudCheckService;

    @Transactional
    public Conversation startOrGetConversation(UUID leadId, UUID vendorUserId) {
        return conversationRepository.findByLeadIdAndVendorUserId(leadId, vendorUserId)
                .orElseGet(() -> {
                    Lead lead = leadService.getById(leadId);
                    User vendorUser = userService.getById(vendorUserId);

                    Conversation conversation = new Conversation();
                    conversation.setLead(lead);
                    conversation.setReferrer(lead.getEvent().getReferrer());
                    conversation.setVendorUser(vendorUser);
                    return conversationRepository.save(conversation);
                });
    }

    @Transactional
    public Message sendMessage(UUID conversationId, UUID senderId, String content) {
        Conversation conversation = getOwnedConversation(conversationId, senderId);
        Lead lead = conversation.getLead();

        if (lead.getStatus() != LeadStatus.UNLOCKED && ContactLeakDetector.containsLikelyContactInfo(content)) {
            // Deliberately not logging the raw content, and not passing it
            // to fraud/ either — the whole point is this might contain a
            // phone number or email; persisting it anywhere (logs, a flag's
            // reason text) would just relocate the leak rather than
            // prevent it. The flag records that an attempt happened and by
            // whom, which is what a reviewer actually needs.
            log.warn("Blocked a message on conversation {} from sender {} — likely contact info before unlock (length={})",
                    conversationId, senderId, content != null ? content.length() : 0);
            fraudCheckService.flag(
                    com.eventiq.backend.fraud.entity.FraudTargetType.MESSAGE, conversationId,
                    "PRE_UNLOCK_CONTACT_INFO_ATTEMPT", 30,
                    "Sender " + senderId + " attempted to share contact details before lead unlock");
            throw new BadRequestException("CONTACT_INFO_BLOCKED",
                    "This message appears to contain contact details, which can't be shared before the lead is unlocked");
        }

        Message message = new Message();
        message.setConversationId(conversationId);
        message.setSender(userService.getById(senderId));
        message.setContent(content);

        Message saved = messageRepository.save(message);

        UUID recipientId = conversation.getReferrer().getId().equals(senderId)
                ? conversation.getVendorUser().getId()
                : conversation.getReferrer().getId();
        notificationService.notify(
                recipientId,
                com.eventiq.backend.notification.entity.NotificationType.NEW_MESSAGE,
                "New message",
                "You have a new message about a lead.");

        return saved;
    }

    @Transactional(readOnly = true)
    public CursorPage<Message> listMessages(UUID conversationId, UUID requesterId, String cursor, Integer limit) {
        getOwnedConversation(conversationId, requesterId);
        int pageSize = normalizePageSize(limit);
        CursorCodec.Cursor decoded = cursor != null ? CursorCodec.decode(cursor) : null;

        List<Message> rows = messageRepository.findByConversationIdWithCursor(
                conversationId,
                decoded != null ? decoded.createdAt() : null,
                decoded != null ? decoded.id() : null,
                PageRequest.of(0, pageSize + 1));

        boolean hasMore = rows.size() > pageSize;
        List<Message> page = hasMore ? rows.subList(0, pageSize) : rows;
        String nextCursor = hasMore
                ? CursorCodec.encode(page.get(page.size() - 1).getCreatedAt(), page.get(page.size() - 1).getId())
                : null;

        return new CursorPage<>(page, nextCursor, hasMore);
    }

    @Transactional(readOnly = true)
    public List<Conversation> listOwn(UUID userId) {
        return conversationRepository.findByReferrerIdOrVendorUserIdOrderByCreatedAtDesc(userId, userId);
    }

    private Conversation getOwnedConversation(UUID conversationId, UUID requesterId) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> ResourceNotFoundException.of("Conversation", conversationId));
        boolean isParticipant = conversation.getReferrer().getId().equals(requesterId)
                || conversation.getVendorUser().getId().equals(requesterId);
        if (!isParticipant) {
            throw new ForbiddenException("NOT_CONVERSATION_PARTICIPANT", "You are not part of this conversation");
        }
        return conversation;
    }

    private int normalizePageSize(Integer requested) {
        if (requested == null || requested <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(requested, MAX_PAGE_SIZE);
    }
}
