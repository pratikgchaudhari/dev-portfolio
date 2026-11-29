package dev.portfolio;

/**
 * One page of a list: which page it is, how many pages exist, and which items it shows.
 *
 * @param from index of the first item on the page (inclusive)
 * @param to index after the last item on the page (exclusive)
 */
record Pagination(int page, int totalPages, int totalItems, int from, int to) {

    /**
     * Pages needed for {@code totalItems}; an empty list still has one (empty) page.
     */
    static int pageCount(int totalItems, int perPage) {
        return totalItems == 0 ? 1 : 1 + (totalItems - 1) / perPage;
    }

    /**
     * Describes {@code page} (1-based) of {@code totalItems}; check {@link #exists()} before using the range.
     */
    static Pagination of(int totalItems, int perPage, int page) {
        int totalPages = pageCount(totalItems, perPage);
        int from = Math.min(Math.max(0, (page - 1) * perPage), totalItems);
        int to = Math.min(from + perPage, totalItems);
        return new Pagination(page, totalPages, totalItems, from, to);
    }

    boolean exists() {
        return page >= 1 && page <= totalPages;
    }

    boolean hasPrevious() {
        return page > 1;
    }

    boolean hasNext() {
        return page < totalPages;
    }

    /**
     * 1-based number of the first item shown, or 0 when the list is empty.
     */
    int firstItem() {
        return totalItems == 0 ? 0 : from + 1;
    }
}
