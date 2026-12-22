package com.project_x.messaging.service;

import com.project_x.file.MediaKind;
import com.project_x.messaging.dto.response.MessageAttachmentResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MessagePreviewTests {

    @Test
    void collapsesLineBreaksAndSpaces() {
        assertThat(MessagePreview.of("  Hello\n\nwhen   can I come?  ")).isEqualTo("Hello when can I come?");
    }

    @Test
    void truncatesLongTextWithEllipsis() {
        String preview = MessagePreview.of("a".repeat(150));

        assertThat(preview).hasSize(MessagePreview.MAX_CODE_POINTS + 1).endsWith("…");
    }

    @Test
    void keepsEmojiWholeWhenTruncating() {
        String preview = MessagePreview.of("😀".repeat(120));

        assertThat(preview).isEqualTo("😀".repeat(MessagePreview.MAX_CODE_POINTS) + "…");
    }

    @Test
    void filesOnlyMessagesDescribeTheirFiles() {
        assertThat(MessagePreview.of(null, List.of(file(MediaKind.IMAGE, null)))).isEqualTo("Photo");
        assertThat(MessagePreview.of("  ", List.of(file(MediaKind.IMAGE, null), file(MediaKind.IMAGE, null),
                file(MediaKind.IMAGE, null)))).isEqualTo("3 photos");
        assertThat(MessagePreview.of(null, List.of(file(MediaKind.VIDEO, null)))).isEqualTo("Video");
        assertThat(MessagePreview.of(null, List.of(file(MediaKind.VIDEO, null), file(MediaKind.VIDEO, null))))
                .isEqualTo("2 videos");
        assertThat(MessagePreview.of(null, List.of(file(MediaKind.DOCUMENT, "Tenancy agreement.pdf"))))
                .isEqualTo("Tenancy agreement.pdf");
        assertThat(MessagePreview.of(null, List.of(file(MediaKind.DOCUMENT, null)))).isEqualTo("Document");
        assertThat(MessagePreview.of(null, List.of(file(MediaKind.DOCUMENT, "a.pdf"), file(MediaKind.DOCUMENT, "b.pdf"))))
                .isEqualTo("2 documents");
        assertThat(MessagePreview.of(null, List.of(file(MediaKind.IMAGE, null), file(MediaKind.DOCUMENT, "a.pdf"))))
                .isEqualTo("2 files");
    }

    @Test
    void textWinsOverFiles() {
        assertThat(MessagePreview.of("See attached", List.of(file(MediaKind.IMAGE, null)))).isEqualTo("See attached");
    }

    private static MessageAttachmentResponse file(MediaKind kind, String fileName) {
        return MessageAttachmentResponse.builder().kind(kind).fileName(fileName).build();
    }
}
