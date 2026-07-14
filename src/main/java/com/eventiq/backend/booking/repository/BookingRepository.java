package com.eventiq.backend.booking.repository;

import com.eventiq.backend.booking.entity.Booking;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    Optional<Booking> findByLeadUnlockId(UUID leadUnlockId);
}
