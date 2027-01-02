package com.fahmatrix;

/**
 * Rows to keep when two DataFrames are joined.
 */
public enum JoinType {
    /** Only the rows with a match in both. */
    INNER,
    /** All rows of the first one, with nulls where the second one has no match. */
    LEFT
}
