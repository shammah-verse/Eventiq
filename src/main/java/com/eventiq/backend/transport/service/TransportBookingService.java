package com.eventiq.backend.transport.service;

import com.eventiq.backend.booking.service.BookingService;
import com.eventiq.backend.common.exception.ConflictException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.transport.dto.TransportBookingRequest;
import com.eventiq.backend.transport.entity.TransportBooking;
import com.eventiq.backend.transport.entity.TransportListing;
import com.eventiq.backend.transport.repository.TransportBookingRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TransportBookingService {

    private final TransportBookingRepository transportBookingRepository;
    private final TransportListingService transportListingService;
    private final BookingService bookingService;

    @Transactional
    public TransportBooking attachTripDetails(UUID requesterId, UUID bookingId, TransportBookingRequest request) {
        // Validates the requester is a participant of the underlying
        // Booking (referrer or vendor) before allowing trip details to be
        // attached — reuses booking/'s own ownership check rather than
        // re-deriving it.
        bookingService.getOwnedBooking(requesterId, bookingId);

        if (transportBookingRepository.findByBookingId(bookingId).isPresent()) {
            throw new ConflictException("TRANSPORT_BOOKING_ALREADY_EXISTS", "Trip details already exist for this booking");
        }

        TransportListing listing = transportListingService.getById(request.transportListingId());

        TransportBooking transportBooking = new TransportBooking();
        transportBooking.setBookingId(bookingId);
        transportBooking.setTransportListing(listing);
        transportBooking.setPickupLocation(request.pickupLocation());
        transportBooking.setDropoffLocation(request.dropoffLocation());
        transportBooking.setTripDate(request.tripDate());
        transportBooking.setNotes(request.notes());

        return transportBookingRepository.save(transportBooking);
    }

    @Transactional(readOnly = true)
    public TransportBooking getForBooking(UUID bookingId) {
        return transportBookingRepository.findByBookingId(bookingId)
                .orElseThrow(() -> ResourceNotFoundException.of("TransportBooking (for booking)", bookingId));
    }
}
