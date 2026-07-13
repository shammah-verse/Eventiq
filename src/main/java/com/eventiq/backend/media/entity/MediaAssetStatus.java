package com.eventiq.backend.media.entity;

public enum MediaAssetStatus {
    /** Presigned URL issued, upload not yet confirmed. Reaped after TTL by a future cleanup job. */
    PENDING,
    /** Client confirmed the upload completed and the object was verified to exist in R2. */
    CONFIRMED,
    DELETED
}
