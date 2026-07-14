package com.eventiq.backend.transport.repository;

import com.eventiq.backend.transport.entity.TransportBooking;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransportBookingRepository extends JpaRepository<TransportBooking, UUID> {

    Optional<TransportBooking> findByBookingId(UUID bookingId);
}
