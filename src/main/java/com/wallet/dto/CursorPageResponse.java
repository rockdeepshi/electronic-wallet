package com.wallet.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Generic cursor-based pagination response.
 *
 * <p>Why cursor instead of offset?
 * Offset pagination ({@code LIMIT 100000, 20}) forces the database to scan and
 * discard 100000 rows for every "go to page 5000" request. Cursor pagination
 * uses the last seen id as the boundary, so each page is a constant-cost
 * range scan regardless of how deep the user has scrolled.
 *
 * @param <T> item type
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CursorPageResponse<T> {

    /** Items in this page. */
    private List<T> items;

    /**
     * Cursor to fetch the next page. {@code null} when there are no more items.
     * Clients should pass this value back as the {@code cursor} query parameter.
     */
    private Long nextCursor;

    /** Whether there are more items after this page. */
    private boolean hasMore;
}
