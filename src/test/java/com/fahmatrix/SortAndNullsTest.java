package com.fahmatrix;

import static com.fahmatrix.DataFrameTest.column;
import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class SortAndNullsTest {

    /**
     * Five rows with an id and repeated values.
     */
    private static DataFrame sample() {
        DataFrame df = new DataFrame();
        df.addColumn("id", Arrays.asList(1, 2, 3, 4, 5));
        df.addColumn("city", Arrays.asList("b", "a", null, "b", "a"));
        df.addColumn("age", Arrays.asList(10, 9, 30, 100, null));
        df.addColumn("score", Arrays.asList(1.5, Double.NaN, -2.0, null, 0.0));
        df.addColumn("day", Arrays.asList(LocalDate.of(2024, 1, 2), null, LocalDate.of(2024, 1, 1), null, null));
        return df;
    }

    /**
     * Checks the order or selection of the rows.
     */
    private static void assertIds(DataFrame df, Long... ids) {
        assertEquals(Arrays.asList(ids), column(df, "id"));
    }

    @Test
    void sortsInBothDirectionsWithMissingValuesLast() {
        assertIds(sample().sortBy("age"), 2L, 1L, 3L, 4L, 5L);
        assertIds(sample().sortBy("age", SortOrder.DESC), 4L, 3L, 1L, 2L, 5L);
        assertIds(sample().sortBy("score"), 3L, 5L, 1L, 2L, 4L);
        assertIds(sample().sortBy("score", SortOrder.DESC), 1L, 5L, 3L, 2L, 4L);
        assertIds(sample().sortBy("day"), 3L, 1L, 2L, 4L, 5L);
    }

    @Test
    void equalRowsKeepTheirOrder() {
        assertIds(sample().sortBy("city"), 2L, 5L, 1L, 4L, 3L);
        assertIds(sample().sortBy("city", SortOrder.DESC), 1L, 4L, 2L, 5L, 3L);
    }

    @Test
    void sortsBySeveralColumns() {
        assertIds(sample().sortBy(SortKey.asc("city"), SortKey.desc("id")), 5L, 2L, 4L, 1L, 3L);
        assertIds(sample().sortBy("city", "age"), 2L, 5L, 1L, 4L, 3L);
    }

    @Test
    void sortingKeepsRowLabelsAndTheOriginal() {
        DataFrame df = sample();
        DataFrame sorted = df.sortBy("age", SortOrder.DESC);
        assertEquals(4L, sorted.getByPosition(0, 0));
        assertEquals(4L, sorted.getByLabel("3", "id"));
        assertIds(df, 1L, 2L, 3L, 4L, 5L);
    }

    @Test
    void rejectsColumnsThatCanNotBeSorted() {
        DataFrame df = new DataFrame();
        df.addColumn("a", Arrays.asList(1, "x"));
        assertThrows(IllegalArgumentException.class, () -> df.sortBy("a"));
        assertThrows(IllegalArgumentException.class, () -> df.sortBy("nope"));
        assertThrows(IllegalArgumentException.class, () -> df.sortBy(new String[0]));
    }

    @Test
    void dropsRowsWithNulls() {
        assertIds(sample().dropNulls("city"), 1L, 2L, 4L, 5L);
        assertIds(sample().dropNulls("city", "age"), 1L, 2L, 4L);
        assertIds(sample().dropNulls(), 1L);
        assertThrows(IllegalArgumentException.class, () -> sample().dropNulls("nope"));
    }

    @Test
    void fillsNullsWithoutChangingTheType() {
        DataFrame df = sample();
        assertEquals(List.of(10L, 9L, 30L, 100L, 0L), column(df.fillNulls("age", 0), "age"));
        assertEquals(List.of("b", "a", "?", "b", "a"), column(df.fillNulls("city", "?"), "city"));
        assertEquals(List.of(1.5, Double.NaN, -2.0, 7.0, 0.0), column(df.fillNulls("score", 7), "score"));
        DataFrame filled = df.fillNulls("day", "2000-01-01");
        assertEquals(new Schema.Column("day", ColumnType.DATE, 0), filled.schema().column("day"));
        assertEquals(LocalDate.of(2000, 1, 1), filled.getByPosition(1, 4));
        assertEquals(1, df.getColumn("age").nullCount(), "the original is not changed");
    }

    @Test
    void fillingAColumnWithoutNullsReturnsAnIndependentFrame() {
        DataFrame df = sample();
        DataFrame filled = df.fillNulls("id", 0);
        filled.addColumn("extra", Arrays.asList(1, 2, 3, 4, 5));
        assertFalse(df.getColumnNames().contains("extra"));
    }

    @Test
    void columnsWithoutValuesTakeTheTypeOfTheReplacement() {
        DataFrame df = new DataFrame();
        df.addColumn("a", Arrays.asList(null, null));
        assertEquals(ColumnType.INTEGER, df.fillNulls("a", 1).getColumn("a").type());
        DataFrame decimals = df.asType("a", ColumnType.DECIMAL).fillNulls("a", 1);
        assertEquals(List.of(1.0, 1.0), column(decimals, "a"));
        assertThrows(IllegalArgumentException.class, () -> df.asType("a", ColumnType.INTEGER).fillNulls("a", "x"));
    }

    @Test
    void rejectsReplacementsThatDoNotFit() {
        assertThrows(IllegalArgumentException.class, () -> sample().fillNulls("age", 0.5));
        assertThrows(IllegalArgumentException.class, () -> sample().fillNulls("age", "x"));
        assertThrows(IllegalArgumentException.class, () -> sample().fillNulls("city", 0));
        assertThrows(IllegalArgumentException.class, () -> sample().fillNulls("day", "2024-01-01T10:00"));
        assertThrows(IllegalArgumentException.class, () -> sample().fillNulls("age", null));
    }
}
