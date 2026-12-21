package com.project_x.messaging.dto.response;

import java.util.UUID;

/** Pass nextBefore as the before parameter to load the next, older page. */
public record MessageHistoryMeta(
        boolean hasMore,
        UUID nextBefore
) {
}
