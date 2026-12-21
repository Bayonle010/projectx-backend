package com.project_x.core.paginationhelper;

import com.project_x.core.exception.BadRequestException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

/**
 * Position in a list sorted by (timestamp, id), encoded as an opaque URL-safe
 * token. Clients pass the token back unchanged and must not parse it, so the
 * encoding can change without breaking them.
 *
 * <p>The token is not a security boundary: it is only encoded, not signed.
 * Queries must still filter by what the caller may see; a tampered token can
 * only move the starting point within those rows.</p>
 */
public record TimeIdCursor(Instant timestamp, UUID id) {

    private static final String SEPARATOR = "|";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    public String encode() {
        String raw = timestamp.toString() + SEPARATOR + id;
        return ENCODER.encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Decodes a token from {@link #encode()}; a malformed token is a 400. */
    public static TimeIdCursor decode(String token) {
        try {
            String raw = new String(DECODER.decode(token), StandardCharsets.UTF_8);
            int separator = raw.indexOf(SEPARATOR);
            if (separator < 0) {
                throw new BadRequestException("Invalid cursor");
            }
            return new TimeIdCursor(
                    Instant.parse(raw.substring(0, separator)),
                    UUID.fromString(raw.substring(separator + 1))
            );
        } catch (java.lang.IllegalArgumentException | DateTimeParseException exception) {
            throw new BadRequestException("Invalid cursor");
        }
    }
}
