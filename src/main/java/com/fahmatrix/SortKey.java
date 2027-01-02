package com.fahmatrix;

import java.util.Objects;

/**
 * Column to sort by.
 *
 * @param column column name
 * @param order  direction
 */
public record SortKey(String column, SortOrder order) {

    /**
     * Checks that both parts are given.
     */
    public SortKey {
        Objects.requireNonNull(column, "column");
        Objects.requireNonNull(order, "order");
    }

    /**
     * Sort from the smallest to the largest value
     * <br>
     * 
     * @param column column name
     * @return the sort key
     */
    public static SortKey asc(String column) {
        return new SortKey(column, SortOrder.ASC);
    }

    /**
     * Sort from the largest to the smallest value
     * <br>
     * 
     * @param column column name
     * @return the sort key
     */
    public static SortKey desc(String column) {
        return new SortKey(column, SortOrder.DESC);
    }
}
