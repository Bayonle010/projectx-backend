package com.project_x.messaging.dto.response;

import com.project_x.file.MediaKind;
import lombok.Builder;

import java.util.UUID;

/**
 * One file in a message. Images and videos have a thumbnail and pixel size;
 * videos also a duration; documents a file name.
 */
@Builder
public record MessageAttachmentResponse(
        UUID mediaId,
        MediaKind kind,
        String url,
        String thumbnailUrl,
        String fileName,
        String format,
        Long sizeBytes,
        Integer width,
        Integer height,
        Double durationSeconds
) {
}
