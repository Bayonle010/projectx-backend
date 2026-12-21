package com.project_x.messaging.service;

/** Builds the one-line snippet shown in the inbox for a message. */
public final class MessagePreview {

    static final int MAX_CODE_POINTS = 100;

    private MessagePreview() {
    }

    public static String of(String body) {
        if (body == null) {
            return null;
        }
        String singleLine = body.strip().replaceAll("\\s+", " ");
        if (singleLine.codePointCount(0, singleLine.length()) <= MAX_CODE_POINTS) {
            return singleLine;
        }
        int end = singleLine.offsetByCodePoints(0, MAX_CODE_POINTS);
        return singleLine.substring(0, end).stripTrailing() + "…";
    }
}
