package com.project_x.core.paginationhelper;

import java.util.List;
import java.util.function.Function;

/**
 * Helpers for cursor (keyset) pagination, for feeds where new rows arrive
 * while the user scrolls (chat history, notifications). Unlike offset pages,
 * a cursor never repeats or skips rows when items are added in between.
 *
 * <p>Usage: resolve the limit, query {@link #fetchSize(int)} rows that come
 * after the cursor in a stable order (for example created_at DESC, id DESC),
 * then pass the rows to {@link #toPage}. Cursors are opaque tokens, such as
 * {@link TimeIdCursor#encode()}.</p>
 */
public final class CursorPaginationAdapters {

    public static final int DEFAULT_LIMIT = 30;
    public static final int MAX_LIMIT = 100;

    private CursorPaginationAdapters() {
    }

    /** Normalises the requested limit to 1.MAX_LIMIT, defaulting when missing or invalid. */
    public static int resolveLimit(Integer requestedLimit) {
        if (requestedLimit == null || requestedLimit <= 0) {
            return DEFAULT_LIMIT;
        }
        return Math.min(requestedLimit, MAX_LIMIT);
    }

    /** Rows to query: one more than the limit, which tells whether another page exists. */
    public static int fetchSize(int limit) {
        return limit + 1;
    }

    /**
     * Builds a page from rows fetched with {@link #fetchSize(int)}.
     *
     * @param rows     rows in page order, at most limit + 1
     * @param limit    the resolved limit
     * @param cursorOf the opaque cursor token of a row, used for the last row on the page
     * @param mapper   converts a row to the response item
     */
    public static <R, T> CursorPage<T> toPage(
            List<R> rows,
            int limit,
            Function<R, String> cursorOf,
            Function<R, T> mapper
    ) {
        boolean hasMore = rows.size() > limit;
        List<R> pageRows = hasMore ? rows.subList(0, limit) : rows;
        String nextCursor = hasMore ? cursorOf.apply(pageRows.get(pageRows.size() - 1)) : null;

        List<T> items = pageRows.stream().map(mapper).toList();
        return new CursorPage<>(items, new CursorPaginationMeta(limit, items.size(), hasMore, nextCursor));
    }
}
