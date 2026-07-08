package com.eventiq.backend.media.controller;

import com.eventiq.backend.media.dto.MediaAssetResponse;
import com.eventiq.backend.media.dto.MediaUploadUrlRequest;
import com.eventiq.backend.media.dto.MediaUploadUrlResponse;
import com.eventiq.backend.media.service.MediaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/media")
@RequiredArgsConstructor
@Tag(name = "Media", description = "Signed upload URLs and upload confirmation for images")
public class MediaController {

    private final MediaService mediaService;

    @PostMapping("/upload-url")
    @Operation(summary = "Request a presigned URL to upload an image directly to object storage")
    public ResponseEntity<MediaUploadUrlResponse> requestUploadUrl(
            @Valid @RequestBody MediaUploadUrlRequest request, Authentication authentication) {
        var result = mediaService.generateUploadUrl((UUID) authentication.getPrincipal(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(new MediaUploadUrlResponse(
                result.assetId(), result.uploadUrl(), result.storageKey(), result.expiresInSeconds()));
    }

    @PostMapping("/{assetId}/confirm")
    @Operation(summary = "Confirm a direct upload completed successfully")
    public ResponseEntity<MediaAssetResponse> confirmUpload(
            @PathVariable UUID assetId, Authentication authentication) {
        var asset = mediaService.confirmUpload((UUID) authentication.getPrincipal(), assetId);
        return ResponseEntity.ok(new MediaAssetResponse(
                asset.getId(), asset.getOwnerType(), asset.getOwnerId(),
                mediaService.publicUrl(asset), asset.getContentType(), asset.getStatus().name()));
    }
}
