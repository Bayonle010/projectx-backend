package com.project_x.core.paginationhelper;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CursorPaginationAdaptersTests {

    @Test
    void resolvesMissingOrInvalidLimitToDefault() {
        assertThat(CursorPaginationAdapters.resolveLimit(null)).isEqualTo(CursorPaginationAdapters.DEFAULT_LIMIT);
        assertThat(CursorPaginationAdapters.resolveLimit(0)).isEqualTo(CursorPaginationAdapters.DEFAULT_LIMIT);
        assertThat(CursorPaginationAdapters.resolveLimit(-5)).isEqualTo(CursorPaginationAdapters.DEFAULT_LIMIT);
    }

    @Test
    void capsLimitAtMaximum() {
        assertThat(CursorPaginationAdapters.resolveLimit(500)).isEqualTo(CursorPaginationAdapters.MAX_LIMIT);
        assertThat(CursorPaginationAdapters.resolveLimit(20)).isEqualTo(20);
    }

    @Test
    void extraRowMeansAnotherPageWithLastItemAsCursor() {
        CursorPage<String> page = CursorPaginationAdapters.toPage(
                List.of(10, 9, 8, 7), 3, row -> "c" + row, row -> "item-" + row);

        assertThat(page.items()).containsExactly("item-10", "item-9", "item-8");
        assertThat(page.meta().hasMore()).isTrue();
        assertThat(page.meta().nextCursor()).isEqualTo("c8");
        assertThat(page.meta().currentCount()).isEqualTo(3);
        assertThat(page.meta().limit()).isEqualTo(3);
    }

    @Test
    void lastPageHasNoCursor() {
        CursorPage<String> page = CursorPaginationAdapters.toPage(
                List.of(2, 1), 3, row -> "c" + row, String::valueOf);

        assertThat(page.items()).containsExactly("2", "1");
        assertThat(page.meta().hasMore()).isFalse();
        assertThat(page.meta().nextCursor()).isNull();
    }

    @Test
    void emptyResultIsAnEmptyLastPage() {
        CursorPage<String> page = CursorPaginationAdapters.toPage(
                List.<Integer>of(), 3, row -> "c" + row, String::valueOf);

        assertThat(page.items()).isEmpty();
        assertThat(page.meta().hasMore()).isFalse();
        assertThat(page.meta().nextCursor()).isNull();
    }
}
