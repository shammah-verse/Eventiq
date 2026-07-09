package com.eventiq.backend.common.dto;

import com.eventiq.backend.common.exception.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Encodes/decodes the opaque cursor used by {@link CursorPage}. The cursor
 * format is {@code base64("<epochMillis>:<uuid>")} — callers must treat it
 * as opaque (per CursorPage's Javadoc) but every module implementing
 * keyset pagination on (createdAt, id) can share this single encoding
 * rather than each reinventing it slightly differently.
 */
public final class CursorCodec {

    private CursorCodec() {
    }

    public record Cursor(Instant createdAt, UUID id) {
    }

    public static String encode(Instant createdAt, UUID id) {
        String raw = createdAt.toEpochMilli() + ":" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static Cursor decode(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split(":", 2);
            return new Cursor(Instant.ofEpochMilli(Long.parseLong(parts[0])), UUID.fromString(parts[1]));
        } catch (RuntimeException e) {
            throw new BadRequestException("INVALID_CURSOR", "The provided pagination cursor is invalid");
        }
    }
}
