package com.project_x.core.paginationhelper;

import com.project_x.core.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TimeIdCursorTests {

    @Test
    void roundTripsThroughUrlSafeToken() {
        TimeIdCursor cursor = new TimeIdCursor(Instant.parse("2026-12-21T09:15:30.123456Z"), UUID.randomUUID());

        String token = cursor.encode();

        assertThat(token).doesNotContain("|", ":", "+", "/", "=");
        assertThat(TimeIdCursor.decode(token)).isEqualTo(cursor);
    }

    @Test
    void rejectsGarbage() {
        assertThatThrownBy(() -> TimeIdCursor.decode("%%%")).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> TimeIdCursor.decode(encode("no-separator"))).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> TimeIdCursor.decode(encode("yesterday|" + UUID.randomUUID()))).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> TimeIdCursor.decode(encode("2026-12-21T09:00:00Z|not-a-uuid"))).isInstanceOf(BadRequestException.class);
    }

    private static String encode(String raw) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes());
    }
}
