package com.fahmatrix;

import static com.fahmatrix.DataFrameTest.column;
import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class ColumnTypeTest {

    private static final LocalDate DAY = LocalDate.of(2024, 1, 31);

    /**
     * Frame with a single column named "a".
     */
    private static DataFrame frame(Object... values) {
        DataFrame df = new DataFrame();
        df.addColumn("a", Arrays.asList(values));
        return df;
    }

    /**
     * Checks the detected type and the stored values.
     */
    private static void assertStored(ColumnType type, List<?> expected, Object... values) {
        DataFrame df = frame(values);
        assertEquals(type, df.getColumn("a").type());
        assertEquals(expected, column(df, "a"));
    }

    @Test
    void detectsTypes() {
        assertStored(ColumnType.INTEGER, Arrays.asList(1L, null, 3L), 1, null, 3L);
        assertStored(ColumnType.INTEGER, List.of(Long.MAX_VALUE, Long.MIN_VALUE), Long.MAX_VALUE, Long.MIN_VALUE);
        assertStored(ColumnType.DECIMAL, Arrays.asList(1.0, 2.5, null), 1, 2.5f, null);
        assertStored(ColumnType.BOOLEAN, Arrays.asList(true, null), true, null);
        assertStored(ColumnType.DATE, List.of(DAY), DAY);
        assertStored(ColumnType.DATE_TIME, List.of(DAY.atStartOfDay(), DAY.atTime(1, 2)), DAY, DAY.atTime(1, 2));
        assertStored(ColumnType.TEXT, List.of("x", ""), "x", "");
        assertStored(ColumnType.TEXT, Arrays.asList(null, null), null, null);
    }

    @Test
    void mixedValuesAreNotChanged() {
        assertStored(ColumnType.MIXED, List.of(12, "n/a", 1.5), 12, "n/a", 1.5);
        assertStored(ColumnType.MIXED, List.of(new BigDecimal("0.10")), new BigDecimal("0.10"));
        // 2^53 + 1 can't be stored exactly as a double
        assertStored(ColumnType.MIXED, List.of(9007199254740993L, 0.5), 9007199254740993L, 0.5);
    }

    @Test
    void statisticsOfMixedColumnsUseTheNumbers() {
        assertEquals(13.5, frame(12, "n/a", 1.5).getColumn("a").sum().getAsDouble());
    }

    @Test
    void schemaDescribesColumns() {
        DataFrame df = frame(1, null, 3);
        df.addColumn("b", Arrays.asList("x", "y", "z"));
        Schema schema = df.schema();
        assertEquals(new Schema.Column("a", ColumnType.INTEGER, 1), schema.column("a"));
        assertEquals("3 rows\na: INTEGER, 1 null\nb: TEXT", schema.toString());
        assertThrows(IllegalArgumentException.class, () -> schema.column("c"));
    }

    @Test
    void selectionKeepsTypesAndNulls() {
        DataFrame df = frame(1, null, 3, null, 5);
        DataFrame rows = df.getRowsByPosition(3, 2);
        assertEquals(Arrays.asList(null, 3L), column(rows, "a"));
        assertEquals(new Schema.Column("a", ColumnType.INTEGER, 1), rows.schema().column("a"));
        assertEquals(ColumnType.INTEGER, df.filterEquals("a", "9").getColumn("a").type());
    }

    @Test
    void addedDataIsCopied() {
        List<Object> values = Arrays.asList("x", "y");
        DataFrame df = new DataFrame();
        df.addColumn("a", values);
        values.set(0, "changed");
        assertEquals(List.of("x", "y"), column(df, "a"));
    }

    @Test
    void convertsText() {
        assertEquals(Arrays.asList(12L, 7L, null), converted(ColumnType.INTEGER, "12", " 007 ", " "));
        assertEquals(List.of(1.5, 2.0, -1000.0), converted(ColumnType.DECIMAL, "1.5", 2, "-1e3"));
        assertEquals(List.of(5.0, 0.5, 7.0, 120.0), converted(ColumnType.DECIMAL, "5.", ".5", "+007", "1.2E+2"));
        assertEquals(List.of(true, false), converted(ColumnType.BOOLEAN, "TRUE", "false"));
        assertEquals(List.of(DAY), converted(ColumnType.DATE, "2024-01-31"));
        assertEquals(List.of(DAY.atTime(10, 15), DAY.atTime(10, 15), DAY.atStartOfDay()),
                converted(ColumnType.DATE_TIME, "2024-01-31T10:15", "2024-01-31 10:15", "2024-01-31"));
        assertEquals(List.of("1", "x"), converted(ColumnType.TEXT, 1, "x"));
    }

    /**
     * Values of a column after converting it.
     */
    private static List<Object> converted(ColumnType type, Object... values) {
        DataFrame df = frame(values).asType("a", type);
        assertEquals(type, df.getColumn("a").type());
        return column(df, "a");
    }

    @Test
    void convertsToTheRequestedTypeWithoutAnyValue() {
        assertEquals(Arrays.asList(null, null), converted(ColumnType.DECIMAL, null, null));
        assertEquals(Arrays.asList(1L, null), converted(ColumnType.MIXED, 1, null));
    }

    @Test
    void conversionNeverLosesInformation() {
        Object[][] bad = { { ColumnType.INTEGER, 1.5 }, { ColumnType.INTEGER, "1.0" }, { ColumnType.INTEGER, true },
                { ColumnType.DECIMAL, "1.5f" }, { ColumnType.DECIMAL, "NaN" }, { ColumnType.BOOLEAN, "yes" },
                { ColumnType.DATE, "31/01/2024" }, { ColumnType.DATE, "2024-02-30" },
                { ColumnType.DATE, LocalDateTime.of(2024, 1, 31, 10, 0) }, { ColumnType.DATE_TIME, 5 } };
        for (Object[] pair : bad) {
            DataFrame df = frame(pair[1]);
            assertThrows(IllegalArgumentException.class, () -> df.asType("a", (ColumnType) pair[0]),
                    () -> pair[1] + " to " + pair[0]);
        }
    }

    @Test
    void longTextIsRejectedQuickly() {
        DataFrame df = frame("1".repeat(100_000) + "x");
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertThrows(IllegalArgumentException.class,
                () -> df.asType("a", ColumnType.DECIMAL)));
    }

    @Test
    void failedConversionListsTheValues() {
        DataFrame df = frame(1, "n/a", "x", "x", "x", "x", "x");
        String message = assertThrows(IllegalArgumentException.class, () -> df.asType("a", ColumnType.INTEGER))
                .getMessage();
        assertEquals("Column 'a' has 6 values that can't be converted to INTEGER: 'n/a' (row 1), 'x' (row 2), "
                + "'x' (row 3), 'x' (row 4), 'x' (row 5), ...", message);
    }

    @Test
    void chosenTextsConvertToNull() {
        DataFrame df = frame(12, "n/a", "-", "15");
        assertEquals(Arrays.asList(12L, null, null, 15L), column(df.asType("a", ColumnType.INTEGER, "n/a", "-"), "a"));
        assertEquals(ColumnType.MIXED, df.getColumn("a").type(), "the original is not changed");
    }
}
