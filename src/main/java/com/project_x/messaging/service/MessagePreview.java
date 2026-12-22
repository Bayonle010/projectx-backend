package com.project_x.messaging.service;

import com.project_x.file.MediaKind;
import com.project_x.messaging.dto.response.MessageAttachmentResponse;

import java.util.List;

/** Builds the one-line snippet shown in the inbox for a message. */
public final class MessagePreview {

    static final int MAX_CODE_POINTS = 100;

    private MessagePreview() {
    }

    /** The text when there is any; otherwise a description of the files, such as "3 photos". */
    public static String of(String body, List<MessageAttachmentResponse> attachments) {
        String text = of(body);
        if (text != null && !text.isEmpty()) {
            return text;
        }
        if (attachments == null || attachments.isEmpty()) {
            return text;
        }
        return describeFiles(attachments);
    }

    public static String of(String body) {
        if (body == null) {
            return null;
        }
        String singleLine = body.strip().replaceAll("\\s+", " ");
        return truncate(singleLine);
    }

    private static String describeFiles(List<MessageAttachmentResponse> attachments) {
        int count = attachments.size();
        MediaKind kind = attachments.getFirst().kind();
        boolean allSameKind = attachments.stream().allMatch(attachment -> attachment.kind() == kind);
        if (!allSameKind) {
            return count + " files";
        }
        return switch (kind) {
            case IMAGE -> count == 1 ? "Photo" : count + " photos";
            case VIDEO -> count == 1 ? "Video" : count + " videos";
            case DOCUMENT -> count == 1 ? documentName(attachments.getFirst()) : count + " documents";
        };
    }

    private static String documentName(MessageAttachmentResponse document) {
        String name = document.fileName();
        return name == null || name.isBlank() ? "Document" : truncate(name.strip());
    }

    private static String truncate(String value) {
        if (value.codePointCount(0, value.length()) <= MAX_CODE_POINTS) {
            return value;
        }
        int end = value.offsetByCodePoints(0, MAX_CODE_POINTS);
        return value.substring(0, end).stripTrailing() + "…";
    }
}
