package com.eventiq.backend.media.repository;

import com.eventiq.backend.media.entity.MediaAsset;
import com.eventiq.backend.media.entity.MediaOwnerType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MediaAssetRepository extends JpaRepository<MediaAsset, UUID> {

    Optional<MediaAsset> findByIdAndUploadedById(UUID id, UUID uploadedById);

    List<MediaAsset> findByOwnerTypeAndOwnerId(MediaOwnerType ownerType, UUID ownerId);
}
