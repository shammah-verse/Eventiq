package com.eventiq.backend.commission.service;

import com.eventiq.backend.commission.dto.CommissionRuleRequest;
import com.eventiq.backend.commission.entity.CommissionRule;
import com.eventiq.backend.commission.repository.CommissionRuleRepository;
import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.event.entity.EventType;
import com.eventiq.backend.event.repository.EventTypeRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns commission rule creation/activation. The only mutation this service
 * ever performs on an existing row is flipping {@code active} to false when
 * superseded — see {@link CommissionRule}'s Javadoc for why the financial
 * fields themselves are treated as write-once.
 */
@Service
@RequiredArgsConstructor
public class CommissionRuleService {

    private static final Logger log = LoggerFactory.getLogger(CommissionRuleService.class);

    private final CommissionRuleRepository commissionRuleRepository;
    private final EventTypeRepository eventTypeRepository;
    private final com.eventiq.backend.audit.service.AuditLogService auditLogService;

    /**
     * Creates a new rule and activates it, deactivating whatever was
     * previously active for the same event type. Both steps happen in one
     * transaction; the database's partial unique index
     * (uq_commission_rules_one_active_per_event_type) is the hard backstop
     * if this method is ever called concurrently for the same event type.
     */
    @Transactional
    public CommissionRule createAndActivate(CommissionRuleRequest request, UUID adminUserId) {
        if (request.referrerShare().add(request.platformShare()).signum() == 0) {
            throw new BadRequestException("INVALID_COMMISSION_SPLIT", "referrerShare + platformShare must be greater than zero");
        }

        EventType eventType = eventTypeRepository.findById(request.eventTypeId())
                .orElseThrow(() -> ResourceNotFoundException.of("EventType", request.eventTypeId()));

        commissionRuleRepository.deactivateActiveForEventType(eventType.getId());

        CommissionRule rule = new CommissionRule();
        rule.setEventType(eventType);
        rule.setUnlockPrice(request.referrerShare().add(request.platformShare()));
        rule.setReferrerShare(request.referrerShare());
        rule.setPlatformShare(request.platformShare());
        rule.setActive(true);

        CommissionRule saved = commissionRuleRepository.save(rule);
        log.info("Activated commission rule {} for event type {} (unlockPrice={})",
                saved.getId(), eventType.getName(), saved.getUnlockPrice());

        auditLogService.recordBestEffort(adminUserId, "COMMISSION_RULE_ACTIVATED", "COMMISSION_RULE", saved.getId(),
                null,
                java.util.Map.of("eventTypeId", eventType.getId().toString(), "unlockPrice", saved.getUnlockPrice(),
                        "referrerShare", saved.getReferrerShare(), "platformShare", saved.getPlatformShare()));

        return saved;
    }

    @Transactional(readOnly = true)
    public CommissionRule getActiveForEventType(UUID eventTypeId) {
        return commissionRuleRepository.findByEventTypeIdAndActiveTrue(eventTypeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No active commission rule exists for this event type — an admin must configure one before leads can be created for it"));
    }

    @Transactional(readOnly = true)
    public CommissionRule getById(UUID commissionRuleId) {
        return commissionRuleRepository.findById(commissionRuleId)
                .orElseThrow(() -> ResourceNotFoundException.of("CommissionRule", commissionRuleId));
    }
}
