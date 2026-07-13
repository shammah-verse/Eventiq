package com.eventiq.backend.availability.controller;

import com.eventiq.backend.availability.dto.AvailabilitySettingsRequest;
import com.eventiq.backend.availability.dto.AvailabilitySettingsResponse;
import com.eventiq.backend.availability.dto.BlockedDateRequest;
import com.eventiq.backend.availability.dto.BlockedDateResponse;
import com.eventiq.backend.availability.mapper.AvailabilityMapper;
import com.eventiq.backend.availability.service.AvailabilityService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/vendors/me/availability")
@RequiredArgsConstructor
@PreAuthorize("hasRole('VENDOR')")
@Tag(name = "Vendor Availability", description = "Vendor calendar and working-hours self-service")
public class AvailabilityController {

    private final AvailabilityService availabilityService;
    private final AvailabilityMapper availabilityMapper;

    @GetMapping
    @Operation(summary = "Get the current vendor's availability settings")
    public ResponseEntity<AvailabilitySettingsResponse> getSettings(Authentication authentication) {
        var availability = availabilityService.getOrCreateForOwner(userId(authentication));
        return ResponseEntity.ok(availabilityMapper.toResponse(availability));
    }

    @PutMapping
    @Operation(summary = "Update the current vendor's working hours and booking limits")
    public ResponseEntity<AvailabilitySettingsResponse> updateSettings(
            @Valid @RequestBody AvailabilitySettingsRequest request, Authentication authentication) {
        var availability = availabilityService.updateSettings(userId(authentication), request);
        return ResponseEntity.ok(availabilityMapper.toResponse(availability));
    }

    @GetMapping("/blocked-dates")
    @Operation(summary = "List the current vendor's blocked-out dates")
    public ResponseEntity<List<BlockedDateResponse>> listBlockedDates(Authentication authentication) {
        var blockedDates = availabilityService.listBlockedDatesForOwner(userId(authentication)).stream()
                .map(availabilityMapper::toResponse)
                .toList();
        return ResponseEntity.ok(blockedDates);
    }

    @PostMapping("/blocked-dates")
    @Operation(summary = "Block out a date on the current vendor's calendar")
    public ResponseEntity<BlockedDateResponse> addBlockedDate(
            @Valid @RequestBody BlockedDateRequest request, Authentication authentication) {
        var blockedDate = availabilityService.addBlockedDate(userId(authentication), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(availabilityMapper.toResponse(blockedDate));
    }

    @DeleteMapping("/blocked-dates/{blockedDateId}")
    @Operation(summary = "Unblock a previously blocked date")
    public ResponseEntity<Void> removeBlockedDate(@PathVariable UUID blockedDateId, Authentication authentication) {
        availabilityService.removeBlockedDate(userId(authentication), blockedDateId);
        return ResponseEntity.noContent().build();
    }

    private UUID userId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
