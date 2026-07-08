package com.eventiq.backend.vendor.entity;

/**
 * Vendor service categories. Stored as a text array on VendorProfile
 * (Postgres TEXT[], GIN-indexed) rather than a join table — categories are
 * a small, mostly-static enum set, and a GIN index on the array gives
 * "vendor offers category X" search performance without join overhead.
 * Extend this enum, not the migration's CHECK constraint (there isn't
 * one — see V2 migration comment), when the catalog grows.
 */
public enum VendorCategory {
    CATERING,
    PHOTOGRAPHY,
    VIDEOGRAPHY,
    DECOR,
    VENUE,
    MUSIC_DJ,
    MUSIC_LIVE,
    MC_HOSTING,
    TRANSPORT,
    MAKEUP_HAIR,
    CAKES_CONFECTIONERY,
    EVENT_PLANNING,
    SECURITY,
    TENTS_SEATING,
    OTHER
}
