package com.eventiq.backend.transport.controller;

import com.eventiq.backend.transport.dto.TransportBookingRequest;
import com.eventiq.backend.transport.dto.TransportBookingResponse;
import com.eventiq.backend.transport.dto.TransportListingRequest;
import com.eventiq.backend.transport.dto.TransportListingResponse;
import com.eventiq.backend.transport.entity.TransportBooking;
import com.eventiq.backend.transport.entity.TransportListing;
import com.eventiq.backend.transport.service.TransportBookingService;
import com.eventiq.backend.transport.service.TransportListingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Transport", description = "Transport-category vendor listings and trip booking details")
public class TransportController {

    private final TransportListingService transportListingService;
    private final TransportBookingService transportBookingService;

    @PostMapping("/api/v1/transport/listings")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "Create a transport listing (vendor must have TRANSPORT in their categories)")
    public ResponseEntity<TransportListingResponse> create(
            @Valid @RequestBody TransportListingRequest request, Authentication authentication) {
        var listing = transportListingService.create(userId(authentication), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(listing));
    }

    @PutMapping("/api/v1/transport/listings/{listingId}")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "Update a transport listing")
    public ResponseEntity<TransportListingResponse> update(
            @PathVariable UUID listingId, @Valid @RequestBody TransportListingRequest request, Authentication authentication) {
        var listing = transportListingService.update(userId(authentication), listingId, request);
        return ResponseEntity.ok(toResponse(listing));
    }

    @GetMapping("/api/v1/vendors/{vendorId}/transport/listings")
    @Operation(summary = "List a vendor's transport listings")
    public ResponseEntity<List<TransportListingResponse>> listForVendor(@PathVariable UUID vendorId) {
        var listings = transportListingService.listForVendor(vendorId).stream().map(this::toResponse).toList();
        return ResponseEntity.ok(listings);
    }

    @PostMapping("/api/v1/bookings/{bookingId}/transport-details")
    @Operation(summary = "Attach trip details (pickup/dropoff/date) to a booking")
    public ResponseEntity<TransportBookingResponse> attachTripDetails(
            @PathVariable UUID bookingId, @Valid @RequestBody TransportBookingRequest request, Authentication authentication) {
        var transportBooking = transportBookingService.attachTripDetails(userId(authentication), bookingId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(transportBooking));
    }

    @GetMapping("/api/v1/bookings/{bookingId}/transport-details")
    @Operation(summary = "Get a booking's trip details")
    public ResponseEntity<TransportBookingResponse> getTripDetails(@PathVariable UUID bookingId) {
        return ResponseEntity.ok(toResponse(transportBookingService.getForBooking(bookingId)));
    }

    private TransportListingResponse toResponse(TransportListing listing) {
        return new TransportListingResponse(
                listing.getId(), listing.getVehicleType(), listing.getCapacity(),
                listing.getFlatRate(), listing.getRatePerKm(), listing.isActive());
    }

    private TransportBookingResponse toResponse(TransportBooking transportBooking) {
        return new TransportBookingResponse(
                transportBooking.getId(), transportBooking.getBookingId(), transportBooking.getTransportListing().getId(),
                transportBooking.getPickupLocation(), transportBooking.getDropoffLocation(),
                transportBooking.getTripDate(), transportBooking.getNotes());
    }

    private UUID userId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
