package com.project_x.preference.dto.response;

import java.util.UUID;

public record PreferenceOptionResponse(
        UUID id,
        String name
) {
}
