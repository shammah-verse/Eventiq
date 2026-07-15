package com.eventiq.backend.transport.service;

import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.transport.dto.TransportListingRequest;
import com.eventiq.backend.transport.entity.TransportListing;
import com.eventiq.backend.transport.repository.TransportListingRepository;
import com.eventiq.backend.vendor.entity.VendorCategory;
import com.eventiq.backend.vendor.entity.VendorProfile;
import com.eventiq.backend.vendor.service.VendorProfileService;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TransportListingService {

    private final TransportListingRepository transportListingRepository;
    private final VendorProfileService vendorProfileService;

    @Transactional
    public TransportListing create(UUID vendorUserId, TransportListingRequest request) {
        VendorProfile vendor = requireTransportVendor(vendorUserId);
        validateHasARate(request);

        TransportListing listing = new TransportListing();
        listing.setVendor(vendor);
        applyRequest(listing, request);
        return transportListingRepository.save(listing);
    }

    @Transactional
    public TransportListing update(UUID vendorUserId, UUID listingId, TransportListingRequest request) {
        VendorProfile vendor = requireTransportVendor(vendorUserId);
        validateHasARate(request);

        TransportListing listing = transportListingRepository.findByIdAndVendorId(listingId, vendor.getId())
                .orElseThrow(() -> ResourceNotFoundException.of("TransportListing", listingId));
        applyRequest(listing, request);
        return transportListingRepository.save(listing);
    }

    @Transactional(readOnly = true)
    public List<TransportListing> listForVendor(UUID vendorProfileId) {
        return transportListingRepository.findByVendorIdOrderByCreatedAtDesc(vendorProfileId);
    }

    @Transactional(readOnly = true)
    public TransportListing getById(UUID listingId) {
        return transportListingRepository.findById(listingId)
                .orElseThrow(() -> ResourceNotFoundException.of("TransportListing", listingId));
    }

    private VendorProfile requireTransportVendor(UUID vendorUserId) {
        VendorProfile vendor = vendorProfileService.getByUserId(vendorUserId);
        boolean offersTransport = Arrays.asList(vendor.getCategories()).contains(VendorCategory.TRANSPORT.name());
        if (!offersTransport) {
            throw new BadRequestException("NOT_A_TRANSPORT_VENDOR",
                    "Add TRANSPORT to your vendor profile categories before creating transport listings");
        }
        return vendor;
    }

    private void validateHasARate(TransportListingRequest request) {
        if (request.flatRate() == null && request.ratePerKm() == null) {
            throw new BadRequestException("MISSING_RATE", "Provide at least one of flatRate or ratePerKm");
        }
    }

    private void applyRequest(TransportListing listing, TransportListingRequest request) {
        listing.setVehicleType(request.vehicleType());
        listing.setCapacity(request.capacity());
        listing.setFlatRate(request.flatRate());
        listing.setRatePerKm(request.ratePerKm());
    }
}
