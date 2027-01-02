package com.fahmatrix;

import static com.fahmatrix.DataFrameTest.column;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class JoinTest {

    /**
     * Frame with an "id" column and another one.
     */
    private static DataFrame frame(String name, List<Object> ids, List<Object> values) {
        DataFrame df = new DataFrame();
        df.addColumn("id", ids);
        df.addColumn(name, values);
        return df;
    }

    private final DataFrame left = frame("a", Arrays.asList(1, 2, null, 3, 2), Arrays.asList("p", "q", "r", "s", "t"));
    private final DataFrame right = frame("b", Arrays.asList(2, 4, null, 1, 2), Arrays.asList(20, 40, 0, 10, 21));

    @Test
    void innerJoinKeepsMatchesAndRepeatsRows() {
        DataFrame joined = left.join(right, "id");
        assertEquals(List.of("id", "a", "b"), joined.getColumnNames());
        assertEquals(List.of(1L, 2L, 2L, 2L, 2L), column(joined, "id"));
        assertEquals(List.of("p", "q", "q", "t", "t"), column(joined, "a"));
        assertEquals(List.of(10L, 20L, 21L, 20L, 21L), column(joined, "b"));
        assertEquals("t", joined.getByLabel("4", "a"));
    }

    @Test
    void leftJoinKeepsAllRowsOfTheFirst() {
        DataFrame joined = left.join(right, JoinType.LEFT, "id");
        assertEquals(Arrays.asList(1L, 2L, 2L, null, 3L, 2L, 2L), column(joined, "id"));
        assertEquals(Arrays.asList(10L, 20L, 21L, null, null, 20L, 21L), column(joined, "b"));
        assertEquals(new Schema.Column("b", ColumnType.INTEGER, 2), joined.schema().column("b"));
    }

    @Test
    void joinsOnSeveralColumns() {
        DataFrame first = frame("k", Arrays.asList(1, 1, 2), Arrays.asList("x", "y", "x"));
        DataFrame second = frame("k", Arrays.asList(1, 2), Arrays.asList("y", "x"));
        second.addColumn("v", Arrays.asList(true, false));
        DataFrame joined = first.join(second, "id", "k");
        assertEquals(List.of("y", "x"), column(joined, "k"));
        assertEquals(List.of(true, false), column(joined, "v"));
    }

    @Test
    void wholeNumbersMatchDecimals() {
        DataFrame decimals = frame("b", Arrays.asList(1.0, 2.5), Arrays.asList("one", "other"));
        assertEquals(List.of("one"), column(left.join(decimals, "id"), "b"));
    }

    @Test
    void repeatedColumnNamesGetASuffix() {
        DataFrame other = frame("a", Arrays.asList(1), Arrays.asList("other"));
        DataFrame joined = left.join(other, "id");
        assertEquals(List.of("id", "a", "a_right"), joined.getColumnNames());
        assertThrows(IllegalArgumentException.class, () -> joined.join(other, "id"));
    }

    @Test
    void emptyFramesCanBeJoined() {
        DataFrame none = right.filterEquals("b", "none");
        assertEquals(0, left.join(none, "id").schema().rowCount());
        assertEquals(5, left.join(none, JoinType.LEFT, "id").getColumn("b").nullCount());
        assertEquals(0, none.join(left, JoinType.LEFT, "id").schema().rowCount());
    }

    @Test
    void rejectsInvalidRequests() {
        DataFrame text = frame("b", Arrays.asList("1"), Arrays.asList(1));
        String message = assertThrows(IllegalArgumentException.class, () -> left.join(text, "id")).getMessage();
        assertTrue(message.contains("asType"), message);
        assertThrows(IllegalArgumentException.class, () -> left.join(right, "a"));
        assertThrows(IllegalArgumentException.class, () -> left.join(right));
    }

    @Test
    void renamesColumnsInPlace() {
        DataFrame renamed = left.renameColumn("id", "key");
        assertEquals(List.of("key", "a"), renamed.getColumnNames());
        assertEquals(List.of("id", "a"), left.getColumnNames());
        assertThrows(IllegalArgumentException.class, () -> left.renameColumn("id", "a"));
        assertThrows(IllegalArgumentException.class, () -> left.renameColumn("nope", "x"));
    }
}
