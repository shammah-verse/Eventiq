package com.eventiq.backend.media.entity;

/**
 * What kind of record a MediaAsset is attached to. Deliberately a plain
 * string-backed enum rather than a polymorphic JPA association — media
 * needs to attach to very different entity types (vendor profiles today;
 * events, disputes, reviews later) and a single ownerType/ownerId pair is
 * simpler than a discriminator-based inheritance hierarchy for what is,
 * functionally, just a tagged foreign key.
 */
public enum MediaOwnerType {
    VENDOR_PROFILE,
    EVENT
}
