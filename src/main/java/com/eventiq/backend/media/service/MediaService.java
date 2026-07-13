package com.eventiq.backend.media.service;

import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.common.exception.ForbiddenException;
import com.eventiq.backend.common.exception.ResourceNotFoundException;
import com.eventiq.backend.config.R2Properties;
import com.eventiq.backend.event.service.EventService;
import com.eventiq.backend.media.dto.MediaUploadUrlRequest;
import com.eventiq.backend.media.entity.MediaAsset;
import com.eventiq.backend.media.entity.MediaAssetStatus;
import com.eventiq.backend.media.entity.MediaOwnerType;
import com.eventiq.backend.media.repository.MediaAssetRepository;
import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.user.service.UserService;
import com.eventiq.backend.vendor.service.VendorProfileService;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Issues presigned R2 upload URLs and confirms completed uploads.
 *
 * Ownership model: only the owner of the target resource (or an admin) may
 * request an upload URL for it — e.g. a vendor can only attach media to
 * their own VendorProfile, a referrer only to their own Event. This calls
 * through VendorProfileService/EventService's public methods rather than
 * their repositories directly, per Section 2.
 */
@Service
@RequiredArgsConstructor
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);
    private static final Map<String, String> CONTENT_TYPE_TO_EXTENSION = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private final MediaAssetRepository mediaAssetRepository;
    private final UserService userService;
    private final VendorProfileService vendorProfileService;
    private final EventService eventService;
    private final R2Properties r2Properties;
    private final S3Client r2Client;
    private final S3Presigner r2Presigner;

    @Transactional
    public MediaUploadUrl generateUploadUrl(UUID requesterId, MediaUploadUrlRequest request) {
        requireR2Configured();
        assertOwnership(requesterId, request.ownerType(), request.ownerId());

        User uploader = userService.getById(requesterId);
        String extension = CONTENT_TYPE_TO_EXTENSION.get(request.contentType());
        String storageKey = "%s/%s/%s.%s".formatted(
                request.ownerType().name().toLowerCase(), request.ownerId(), UUID.randomUUID(), extension);

        MediaAsset asset = new MediaAsset();
        asset.setOwnerType(request.ownerType());
        asset.setOwnerId(request.ownerId());
        asset.setStorageKey(storageKey);
        asset.setContentType(request.contentType());
        asset.setStatus(MediaAssetStatus.PENDING);
        asset.setUploadedBy(uploader);
        MediaAsset saved = mediaAssetRepository.save(asset);

        Duration ttl = Duration.ofMinutes(r2Properties.getUploadUrlTtlMinutes());
        PutObjectRequest putRequest = PutObjectRequest.builder()
                .bucket(r2Properties.getBucketName())
                .key(storageKey)
                .contentType(request.contentType())
                .build();
        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(putRequest)
                .build();

        String uploadUrl = r2Presigner.presignPutObject(presignRequest).url().toString();
        log.info("Issued upload URL for {} {} (asset {})", request.ownerType(), request.ownerId(), saved.getId());

        return new MediaUploadUrl(saved.getId(), uploadUrl, storageKey, ttl.toSeconds());
    }

    @Transactional
    public MediaAsset confirmUpload(UUID requesterId, UUID assetId) {
        requireR2Configured();

        MediaAsset asset = mediaAssetRepository.findByIdAndUploadedById(assetId, requesterId)
                .orElseThrow(() -> ResourceNotFoundException.of("MediaAsset", assetId));

        if (asset.getStatus() == MediaAssetStatus.CONFIRMED) {
            return asset;
        }

        // Verify the object actually landed in R2 rather than trusting the
        // client's word for it — a client calling "confirm" without ever
        // uploading would otherwise let a broken/missing image reference
        // slip into, e.g., a vendor's public profile.
        try {
            r2Client.headObject(HeadObjectRequest.builder()
                    .bucket(r2Properties.getBucketName())
                    .key(asset.getStorageKey())
                    .build());
        } catch (NoSuchKeyException e) {
            throw new BadRequestException("UPLOAD_NOT_FOUND",
                    "No object was found at the presigned URL — upload it before confirming");
        }

        asset.setStatus(MediaAssetStatus.CONFIRMED);
        return mediaAssetRepository.save(asset);
    }

    public String publicUrl(MediaAsset asset) {
        if (r2Properties.getPublicBaseUrl() == null || r2Properties.getPublicBaseUrl().isBlank()) {
            return null;
        }
        String base = r2Properties.getPublicBaseUrl().endsWith("/")
                ? r2Properties.getPublicBaseUrl().substring(0, r2Properties.getPublicBaseUrl().length() - 1)
                : r2Properties.getPublicBaseUrl();
        return base + "/" + asset.getStorageKey();
    }

    private void assertOwnership(UUID requesterId, MediaOwnerType ownerType, UUID ownerId) {
        // Note: the two branches use different failure signals deliberately.
        // getOwnedByReferrer() already throws ResourceNotFoundException for
        // "not yours" (it never reveals whether an event exists under
        // someone else's account), so EVENT ownership just needs to call it
        // and let that propagate. VENDOR_PROFILE has no such built-in check
        // in VendorProfileService.getById(), so ownership is verified here
        // explicitly and turned into a ForbiddenException.
        switch (ownerType) {
            case VENDOR_PROFILE -> {
                boolean owns = vendorProfileService.getById(ownerId).getUser().getId().equals(requesterId);
                if (!owns) {
                    throw new ForbiddenException("NOT_RESOURCE_OWNER", "You do not own this resource");
                }
            }
            case EVENT -> eventService.getOwnedByReferrer(ownerId, requesterId);
        }
    }

    private void requireR2Configured() {
        if (!r2Properties.isConfigured()) {
            throw new BadRequestException("MEDIA_STORAGE_NOT_CONFIGURED",
                    "Media uploads are not available: object storage is not configured on this environment");
        }
    }

    public record MediaUploadUrl(UUID assetId, String uploadUrl, String storageKey, long expiresInSeconds) {
    }
}
