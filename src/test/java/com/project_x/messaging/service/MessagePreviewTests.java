package com.project_x.messaging.service;

import org.junit.jupiter.api.Test;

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
}
