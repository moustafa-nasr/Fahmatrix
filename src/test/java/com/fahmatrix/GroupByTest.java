package com.fahmatrix;

import static com.fahmatrix.Aggregation.*;
import static com.fahmatrix.DataFrameTest.column;
import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class GroupByTest {

    private static final LocalDate DAY = LocalDate.of(2024, 1, 31);

    /**
     * Six rows in the groups "a", "b" and null.
     */
    private static DataFrame sample() {
        DataFrame df = new DataFrame();
        df.addColumn("key", Arrays.asList("b", "a", "b", null, "a", null));
        df.addColumn("n", Arrays.asList(1, 2, 4, null, null, null));
        df.addColumn("x", Arrays.asList(0.5, Double.NaN, 1.5, 2.0, 3.0, null));
        df.addColumn("text", Arrays.asList("z", "y", "x", "x", null, "x"));
        df.addColumn("day", Arrays.asList(DAY, null, DAY.plusDays(1), DAY, DAY, DAY));
        return df;
    }

    /**
     * Results of one aggregation, for the groups "b", "a" and null.
     */
    private static List<Object> results(Aggregation aggregation) {
        return column(sample().groupBy("key").agg(aggregation), aggregation.name());
    }

    @Test
    void groupsAreInOrderOfAppearanceAndIncludeNull() {
        DataFrame counts = sample().groupBy("key").count();
        assertEquals(List.of("key", "count"), counts.getColumnNames());
        assertEquals(Arrays.asList("b", "a", null), column(counts, "key"));
        assertEquals(List.of(2L, 2L, 2L), column(counts, "count"));
        assertEquals("a", counts.getByLabel("1", "key"));
    }

    @Test
    void calculatesValuesWithoutTheMissingOnes() {
        assertEquals(Arrays.asList(5L, 2L, null), results(sum("n")));
        assertEquals(Arrays.asList(2.5, 2.0, null), results(mean("n")));
        assertEquals(Arrays.asList(2.5, 2.0, null), results(median("n")));
        assertEquals(Arrays.asList(1.5, 0.0, null), results(stdDev("n")));
        assertEquals(List.of(2L, 1L, 0L), results(count("n")));
        assertEquals(List.of(2.0, 3.0, 2.0), results(sum("x")));
        assertEquals(List.of(2L, 1L, 1L), results(count("x")));
        assertEquals(Arrays.asList(1L, 2L, null), results(min("n")));
        assertEquals(Arrays.asList(4L, 2L, null), results(max("n")));
    }

    @Test
    void textAndDatesHaveMinimumMaximumAndCounts() {
        assertEquals(List.of("x", "y", "x"), results(min("text")));
        assertEquals(List.of(DAY.plusDays(1), DAY, DAY), results(max("day")));
        assertEquals(List.of(2L, 1L, 1L), results(countDistinct("text")));
    }

    @Test
    void resultTypesDoNotDependOnTheValues() {
        Schema schema = sample().groupBy("key").agg(sum("n"), sum("x"), mean("n"), min("day"), count()).schema();
        assertEquals(ColumnType.INTEGER, schema.column("sum_n").type());
        assertEquals(ColumnType.DECIMAL, schema.column("sum_x").type());
        assertEquals(ColumnType.DECIMAL, schema.column("mean_n").type());
        assertEquals(ColumnType.DATE, schema.column("min_day").type());

        DataFrame empty = sample().filterEquals("key", "none").groupBy("key").agg(sum("n"));
        assertEquals(ColumnType.INTEGER, empty.schema().column("sum_n").type());
        assertEquals(0, empty.schema().rowCount());
    }

    @Test
    void groupsBySeveralColumns() {
        DataFrame df = new DataFrame();
        df.addColumn("a", Arrays.asList(1, 1, 2, 1));
        df.addColumn("b", Arrays.asList("x", "y", "x", "x"));
        DataFrame counts = df.groupBy("a", "b").count();
        assertEquals(List.of(1L, 1L, 2L), column(counts, "a"));
        assertEquals(List.of("x", "y", "x"), column(counts, "b"));
        assertEquals(List.of(2L, 1L, 1L), column(counts, "count"));
    }

    @Test
    void equalNumbersAreOneGroup() {
        DataFrame df = new DataFrame();
        df.addColumn("a", Arrays.asList(0.0, -0.0, Double.NaN, null));
        assertEquals(List.of(2L, 2L), column(df.groupBy("a").count(), "count"));
    }

    @Test
    void aggregatesAllRows() {
        DataFrame total = sample().agg(sum("n").as("total"), count());
        assertEquals(List.of(7L), column(total, "total"));
        assertEquals(List.of(6L), column(total, "count"));
        assertEquals(List.of(0L), column(new DataFrame().agg(count()), "count"));
    }

    @Test
    void wholeNumberSumsNeverOverflowSilently() {
        DataFrame df = new DataFrame();
        df.addColumn("n", Arrays.asList(Long.MAX_VALUE, 1));
        assertThrows(ArithmeticException.class, () -> df.agg(sum("n")));
    }

    @Test
    void rejectsInvalidRequests() {
        GroupBy groups = sample().groupBy("key");
        assertThrows(IllegalArgumentException.class, () -> groups.agg(sum("text")));
        assertThrows(IllegalArgumentException.class, () -> groups.agg(mean("nope")));
        assertThrows(IllegalArgumentException.class, () -> groups.agg(sum("n"), sum("n")));
        assertThrows(IllegalArgumentException.class, () -> groups.agg(sum("n").as("key")));
        assertThrows(IllegalArgumentException.class, groups::agg);
        assertThrows(IllegalArgumentException.class, () -> sample().groupBy("nope"));
        assertThrows(IllegalArgumentException.class, () -> sample().groupBy());
        assertThrows(IllegalArgumentException.class, () -> sum(""));
    }
}
