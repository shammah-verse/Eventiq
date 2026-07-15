package com.eventiq.backend.booking.service;

import com.eventiq.backend.booking.entity.Booking;
import com.eventiq.backend.booking.entity.BookingStatus;
import com.eventiq.backend.booking.repository.BookingRepository;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ForbiddenException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.lead.service.LeadService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepository bookingRepository;
    private final LeadService leadService;

    /**
     * Reacts to a lead unlock finalizing — see LeadUnlockedEvent's Javadoc
     * for why this is an event listener rather than lead/ calling this
     * service directly (a circular Spring bean dependency: booking/ already
     * depends on lead/ for ownership checks in getOwnedBooking below).
     */
    @org.springframework.context.event.EventListener
    @Transactional
    public void onLeadUnlocked(com.eventiq.backend.lead.service.LeadUnlockedEvent event) {
        createForUnlock(event.leadUnlockId());
    }

    @Transactional
    public Booking createForUnlock(UUID leadUnlockId) {
        var existing = bookingRepository.findByLeadUnlockId(leadUnlockId);
        if (existing.isPresent()) {
            log.info("Booking already exists for lead unlock {} — skipping duplicate creation", leadUnlockId);
            return existing.get();
        }
        Booking booking = new Booking();
        booking.setLeadUnlockId(leadUnlockId);
        booking.setStatus(BookingStatus.PENDING_CONFIRMATION);
        return bookingRepository.save(booking);
    }

    @Transactional
    public Booking confirm(UUID requesterId, UUID bookingId, BigDecimal bookingFeeAmount) {
        Booking booking = getOwnedBooking(requesterId, bookingId);
        if (booking.getStatus() != BookingStatus.PENDING_CONFIRMATION) {
            throw new ConflictException("BOOKING_NOT_PENDING", "This booking is " + booking.getStatus() + ", not pending confirmation");
        }
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setConfirmedAt(Instant.now());
        booking.setBookingFeeAmount(bookingFeeAmount);
        return bookingRepository.save(booking);
    }

    @Transactional
    public Booking cancel(UUID requesterId, UUID bookingId, String reason) {
        Booking booking = getOwnedBooking(requesterId, bookingId);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ConflictException("BOOKING_ALREADY_CANCELLED", "This booking is already cancelled");
        }
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(Instant.now());
        booking.setCancellationReason(reason);
        return bookingRepository.save(booking);
    }

    @Transactional(readOnly = true)
    public Booking getById(UUID bookingId) {
        return bookingRepository.findById(bookingId).orElseThrow(() -> ResourceNotFoundException.of("Booking", bookingId));
    }

    /**
     * Public so other modules layering onto a Booking (e.g. transport/'s
     * trip-detail attachment) can reuse the same ownership check instead of
     * re-deriving "who is allowed to touch this booking" independently.
     */
    @Transactional(readOnly = true)
    public Booking getOwnedBooking(UUID requesterId, UUID bookingId) {
        Booking booking = getById(bookingId);
        var participants = leadService.getUnlockParticipants(booking.getLeadUnlockId());
        if (!participants.includes(requesterId)) {
            throw new ForbiddenException("NOT_BOOKING_PARTICIPANT", "You are not part of this booking");
        }
        return booking;
    }
}
