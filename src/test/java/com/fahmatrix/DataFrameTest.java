package com.fahmatrix;

import static org.junit.jupiter.api.Assertions.*;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataFrameTest {

    private static final List<String> NAMES = List.of("zeta", "name", "age", "city", "b", "a");

    @TempDir
    Path dir;

    /**
     * All values of a column, in order.
     */
    static List<Object> column(DataFrame df, String name) {
        List<Object> values = new ArrayList<>();
        Series series = df.getColumn(name);
        for (int i = 0; i < series.size(); i++) {
            values.add(series.get(i));
        }
        return values;
    }

    /**
     * Ten rows of text, with column names that a HashMap would reorder.
     */
    private static DataFrame sample() {
        DataFrame df = new DataFrame();
        for (String name : NAMES) {
            List<Object> values = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                values.add(name + i);
            }
            df.addColumn(name, values);
        }
        return df;
    }

    @Test
    void operationsKeepColumnOrder() {
        List<UnaryOperator<DataFrame>> operations = List.of(
                DataFrame::head, DataFrame::tail,
                df -> df.getRowsByLabel("1"),
                df -> df.getRowsByPosition(1),
                df -> df.getColumnsByLabel(NAMES.toArray(new String[0])),
                df -> df.filterContains("name", "1"),
                df -> df.filterEquals("name", "name1"),
                df -> df.filterEqualsIgnoreCase("name", "NAME1"),
                df -> df.filterRegex("name", ".*1"));
        for (int i = 0; i < operations.size(); i++) {
            assertEquals(NAMES, operations.get(i).apply(sample()).getColumnNames(), "operation " + i);
        }
    }

    @Test
    void headAndTailKeepRowLabels() {
        assertEquals("name9", sample().tail(2).getByLabel("9", "name"));
        assertEquals("name8", sample().tail(2).getByPosition(0, 1));
        assertEquals("name1", sample().tail(9).head(3).getByLabel("1", "name"));
        assertEquals(0, sample().head(-1).getColumn("name").size());
        assertEquals(10, sample().tail(99).getColumn("name").size());

        DataFrame custom = new DataFrame(List.of("x", "y", "z"));
        custom.addColumn("a", Arrays.asList(1, 2, 3));
        assertEquals(3L, custom.tail(1).getByLabel("z", "a"));
    }

    @Test
    void rowsAreFoundByLabelAfterFiltering() {
        DataFrame filtered = sample().filterRegex("name", "name[357]");
        assertEquals(List.of("name7", "name3"), column(filtered.getRowsByLabel("7", "missing", "3", "4"), "name"));
        assertEquals("name5", filtered.getByLabel("5", "name"));
        assertThrows(IllegalArgumentException.class, () -> filtered.getByLabel("0", "name"));
        assertThrows(IllegalArgumentException.class, () -> sample().getByLabel("01", "name"));
    }

    @Test
    void columnsMustHaveOneValuePerRow() {
        DataFrame df = sample();
        Exception e = assertThrows(IllegalArgumentException.class, () -> df.addColumn("short", Arrays.asList(1, 2)));
        assertTrue(e.getMessage().contains("short"), e.getMessage());
        assertEquals(NAMES, df.getColumnNames());
        assertThrows(IllegalArgumentException.class,
                () -> new DataFrame(List.of("x"), Map.of("a", Arrays.asList(1, 2))));
    }

    @Test
    void transposeSwapsRowsAndColumns() {
        DataFrame df = new DataFrame(List.of("x", "y"));
        df.addColumn("a", Arrays.asList(1, 2));
        df.addColumn("b", Arrays.asList("t", null));
        DataFrame transposed = df.transpose();
        assertEquals(List.of("x", "y"), transposed.getColumnNames());
        assertEquals("t", transposed.getByLabel("b", "x"));
        assertEquals(2L, transposed.getByLabel("a", "y"));
    }

    @Test
    void selectingColumnsByPositionKeepsAllRows() {
        DataFrame df = sample().getColumnsByPosition(1);
        assertEquals(10, df.getColumn("name").count());
    }

    @Test
    void selectorCombinesPositionsAndLabels() {
        DataFrame df = sample().select().rows(new int[] { 1, 3 }).columns(new String[] { "name", "a" }).get();
        assertEquals(List.of("name", "a"), df.getColumnNames());
        assertEquals(List.of("name1", "name3"), column(df, "name"));

        DataFrame other = sample().select().rows("2").columns(0).get();
        assertEquals(List.of("zeta2"), column(other, "zeta"));
        assertEquals("zeta2", sample().select().rows("2").columns(0).getValue());
        assertEquals("a3", sample().select().rows(3).columns("a").getValue());
    }

    @Test
    void selectingOnlyRowsKeepsAllColumns() {
        assertEquals(NAMES, sample().select().rows("1").get().getColumnNames());
        assertEquals(NAMES, sample().select().rows(1).get().getColumnNames());
    }

    @Test
    void columnSelectionHandlesDuplicateRowLabels() {
        DataFrame df = new DataFrame(List.of("x", "x"));
        df.addColumn("a", Arrays.asList(1, 2));
        assertEquals(List.of(1L, 2L), column(df.getColumnsByLabel("a"), "a"));
    }

    @Test
    void filterWithNoMatchesIsAUsableEmptyFrame() {
        DataFrame none = sample().filterEquals("name", "missing");
        assertEquals(NAMES, none.getColumnNames());
        assertEquals(0, none.getColumn("name").count());
        assertEquals(NAMES, none.head().getColumnNames());
        assertEquals(List.of("name"), none.getColumnsByLabel("name").getColumnNames());
    }

    @Test
    void unknownColumnIsNamedInTheError() {
        Exception e = assertThrows(IllegalArgumentException.class, () -> sample().getColumn("nope"));
        assertTrue(e.getMessage().contains("nope"));
        assertThrows(IllegalArgumentException.class, () -> sample().filterContains("nope", "x"));
    }

    @Test
    void readingAMissingFileThrowsAndKeepsExistingData() {
        String missing = dir.resolve("missing").toString();
        DataFrame df = sample();
        List<Runnable> reads = List.of(() -> df.readCSV(missing), () -> df.readJson(missing),
                () -> df.readXlsx(missing), () -> df.readOds(missing));
        for (Runnable read : reads) {
            Exception e = assertThrows(UncheckedIOException.class, read::run);
            assertTrue(e.getMessage().contains(missing), e.getMessage());
        }
        assertEquals(NAMES, df.getColumnNames());
    }

    @Test
    void writingToAnInvalidPathThrows() {
        String target = dir.toString(); // a directory
        assertThrows(UncheckedIOException.class, () -> sample().writeCSV(target));
        assertThrows(UncheckedIOException.class, () -> sample().writeJson(target));
        assertThrows(UncheckedIOException.class, () -> sample().writeXlsx(target));
        assertThrows(UncheckedIOException.class, () -> sample().writeOds(target));
    }
}
