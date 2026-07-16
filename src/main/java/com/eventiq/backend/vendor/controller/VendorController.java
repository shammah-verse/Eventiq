package com.eventiq.backend.vendor.controller;

import com.eventiq.backend.vendor.dto.VendorPackageRequest;
import com.eventiq.backend.vendor.dto.VendorPackageResponse;
import com.eventiq.backend.vendor.dto.VendorProfileRequest;
import com.eventiq.backend.vendor.dto.VendorProfileResponse;
import com.eventiq.backend.vendor.dto.VerificationDecisionRequest;
import com.eventiq.backend.vendor.mapper.VendorMapper;
import com.eventiq.backend.vendor.service.VendorPackageService;
import com.eventiq.backend.vendor.service.VendorProfileService;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/vendors")
@RequiredArgsConstructor
@Tag(name = "Vendors", description = "Vendor profile, offerings, and verification")
public class VendorController {

    private final VendorProfileService vendorProfileService;
    private final VendorPackageService vendorPackageService;
    private final VendorMapper vendorMapper;

    @PostMapping("/me")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "Create the vendor profile for the current account")
    public ResponseEntity<VendorProfileResponse> createOwnProfile(
            @Valid @RequestBody VendorProfileRequest request, Authentication authentication) {
        var profile = vendorProfileService.createProfile(userId(authentication), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(vendorMapper.toResponse(profile));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "Get the vendor profile for the current account")
    public ResponseEntity<VendorProfileResponse> getOwnProfile(Authentication authentication) {
        var profile = vendorProfileService.getByUserId(userId(authentication));
        return ResponseEntity.ok(vendorMapper.toResponse(profile));
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "Update the vendor profile for the current account")
    public ResponseEntity<VendorProfileResponse> updateOwnProfile(
            @Valid @RequestBody VendorProfileRequest request, Authentication authentication) {
        var profile = vendorProfileService.updateOwnProfile(userId(authentication), request);
        return ResponseEntity.ok(vendorMapper.toResponse(profile));
    }

    @PostMapping("/me/packages")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "Add a package/offering to the current vendor's profile")
    public ResponseEntity<VendorPackageResponse> createPackage(
            @Valid @RequestBody VendorPackageRequest request, Authentication authentication) {
        var vendorPackage = vendorPackageService.create(userId(authentication), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(vendorMapper.toResponse(vendorPackage));
    }

    @GetMapping("/me/packages")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "List the current vendor's packages/offerings")
    public ResponseEntity<List<VendorPackageResponse>> listOwnPackages(Authentication authentication) {
        var profile = vendorProfileService.getByUserId(userId(authentication));
        var packages = vendorPackageService.listForVendor(profile.getId()).stream()
                .map(vendorMapper::toResponse)
                .toList();
        return ResponseEntity.ok(packages);
    }

    @PatchMapping("/me/packages/{packageId}")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "Update one of the current vendor's packages")
    public ResponseEntity<VendorPackageResponse> updatePackage(
            @PathVariable UUID packageId, @Valid @RequestBody VendorPackageRequest request, Authentication authentication) {
        var vendorPackage = vendorPackageService.update(userId(authentication), packageId, request);
        return ResponseEntity.ok(vendorMapper.toResponse(vendorPackage));
    }

    @DeleteMapping("/me/packages/{packageId}")
    @PreAuthorize("hasRole('VENDOR')")
    @Operation(summary = "Remove one of the current vendor's packages")
    public ResponseEntity<Void> deletePackage(@PathVariable UUID packageId, Authentication authentication) {
        vendorPackageService.delete(userId(authentication), packageId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{vendorId}")
    @Operation(summary = "Get a vendor's public profile by id")
    // No @PreAuthorize here — any authenticated user (any role) can view.
    // Not opened to anonymous requests: making this route public in
    // SecurityConfig would require a URL pattern like "/api/v1/vendors/*",
    // which also matches "/api/v1/vendors/me" and would incorrectly bypass
    // that route's role check at the filter-chain level. Revisit if
    // anonymous vendor browsing becomes a real product requirement — the
    // clean fix then is a distinct path prefix (e.g. /api/v1/vendors/public/{id}),
    // not a broader wildcard.
    public ResponseEntity<VendorProfileResponse> getById(@PathVariable UUID vendorId) {
        var profile = vendorProfileService.getById(vendorId);
        return ResponseEntity.ok(vendorMapper.toResponse(profile));
    }

    @PatchMapping("/{vendorId}/verification")
    @PreAuthorize("hasAuthority('VENDOR_APPROVE')")
    @Operation(summary = "Approve, reject, or suspend a vendor's verification status")
    public ResponseEntity<VendorProfileResponse> decideVerification(
            @PathVariable UUID vendorId, @Valid @RequestBody VerificationDecisionRequest request, Authentication authentication) {
        var profile = vendorProfileService.decideVerification(vendorId, request, userId(authentication));
        return ResponseEntity.ok(vendorMapper.toResponse(profile));
    }

    private UUID userId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
