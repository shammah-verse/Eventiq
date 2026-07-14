package com.eventiq.backend.booking.controller;

import com.eventiq.backend.booking.dto.BookingCancelRequest;
import com.eventiq.backend.booking.dto.BookingConfirmRequest;
import com.eventiq.backend.booking.dto.BookingResponse;
import com.eventiq.backend.booking.entity.Booking;
import com.eventiq.backend.booking.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
@Tag(name = "Bookings", description = "Post-unlock booking confirmation")
public class BookingController {

    private final BookingService bookingService;

    @GetMapping("/{bookingId}")
    @Operation(summary = "Get a booking's current status")
    public ResponseEntity<BookingResponse> getById(@PathVariable UUID bookingId) {
        return ResponseEntity.ok(toResponse(bookingService.getById(bookingId)));
    }

    @PatchMapping("/{bookingId}/confirm")
    @Operation(summary = "Confirm a booking took place, optionally recording a booking fee")
    public ResponseEntity<BookingResponse> confirm(
            @PathVariable UUID bookingId, @Valid @RequestBody BookingConfirmRequest request, Authentication authentication) {
        var booking = bookingService.confirm((UUID) authentication.getPrincipal(), bookingId, request.bookingFeeAmount());
        return ResponseEntity.ok(toResponse(booking));
    }

    @PatchMapping("/{bookingId}/cancel")
    @Operation(summary = "Cancel a booking")
    public ResponseEntity<BookingResponse> cancel(
            @PathVariable UUID bookingId, @Valid @RequestBody BookingCancelRequest request, Authentication authentication) {
        var booking = bookingService.cancel((UUID) authentication.getPrincipal(), bookingId, request.reason());
        return ResponseEntity.ok(toResponse(booking));
    }

    private BookingResponse toResponse(Booking booking) {
        return new BookingResponse(
                booking.getId(), booking.getLeadUnlockId(), booking.getStatus().name(),
                booking.getBookingFeeAmount(), booking.getConfirmedAt(), booking.getCancelledAt(), booking.getCancellationReason());
    }
}
