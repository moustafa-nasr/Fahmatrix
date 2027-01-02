package com.fahmatrix;

import static com.fahmatrix.DataFrameTest.column;
import static com.fahmatrix.Filter.col;
import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.regex.PatternSyntaxException;

import org.junit.jupiter.api.Test;

class FilterTest {

    /**
     * Five rows with an id, and missing values in the other columns.
     */
    private static DataFrame people() {
        DataFrame df = new DataFrame();
        df.addColumn("id", Arrays.asList(1, 2, 3, 4, 5));
        df.addColumn("age", Arrays.asList(25, 30, null, 41, 30));
        df.addColumn("score", Arrays.asList(0.1, 2.5, -1.0, Double.NaN, null));
        df.addColumn("city", Arrays.asList("Cairo", "Giza", "Cairo", null, "cairo"));
        df.addColumn("active", Arrays.asList(true, false, true, null, false));
        df.addColumn("joined", Arrays.asList(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 6, 1), null,
                LocalDate.of(2025, 1, 1), LocalDate.of(2023, 1, 1)));
        df.addColumn("mixed", Arrays.asList(1, "1", 2.5, true, null));
        return df;
    }

    /**
     * Checks the ids of the matching rows.
     */
    private static void assertMatches(Filter filter, long... ids) {
        assertEquals(Arrays.stream(ids).boxed().toList(), column(people().filter(filter), "id"), filter::toString);
    }

    @Test
    void comparesNumbers() {
        assertMatches(col("age").eq(30), 2, 5);
        assertMatches(col("age").eq(30.0), 2, 5);
        assertMatches(col("age").ne(30), 1, 4);
        assertMatches(col("age").gt(30), 4);
        assertMatches(col("age").gte(30), 2, 4, 5);
        assertMatches(col("age").lt(30), 1);
        assertMatches(col("age").lte(30), 1, 2, 5);
        assertMatches(col("age").gt(29.5), 2, 4, 5);
        assertMatches(col("age").between(26, 41), 2, 4, 5);
        assertMatches(col("score").lt(1), 1, 3);
        assertMatches(col("score").eq(new BigDecimal("0.1")), 1);
    }

    @Test
    void comparesLargeNumbersExactly() {
        DataFrame df = new DataFrame();
        df.addColumn("n", Arrays.asList(9007199254740992L, 9007199254740993L));
        assertEquals(List.of(9007199254740993L), column(df.filter(col("n").gt(9007199254740992.0)), "n"));
        assertEquals(2, df.filter(col("n").lt(Double.POSITIVE_INFINITY)).getColumn("n").size());

        DataFrame max = new DataFrame();
        max.addColumn("n", Arrays.asList(Long.MAX_VALUE)); // 2^63 - 1, the double is 2^63
        assertEquals(1, max.filter(col("n").lt(0x1p63)).getColumn("n").size());

        DataFrame power = new DataFrame();
        power.addColumn("n", Arrays.asList(1L << 62)); // prints as 4.6116860184273879E18, which is less
        assertEquals(1, power.filter(col("n").eq(0x1p62)).getColumn("n").size());
    }

    @Test
    void comparesTextBooleansAndDates() {
        assertMatches(col("city").eq("Cairo"), 1, 3);
        assertMatches(col("city").gt("Cairo"), 2, 5);
        assertMatches(col("active").eq(true), 1, 3);
        assertMatches(col("active").ne(true), 2, 5);
        assertMatches(col("joined").gte(LocalDate.of(2024, 6, 1)), 2, 4);
        assertMatches(col("joined").between("2024-01-01", "2024-12-31"), 1, 2);
        assertMatches(col("joined").lt("2024-01-01T12:00"), 1, 5);
    }

    @Test
    void searchesText() {
        assertMatches(col("city").contains("air"), 1, 3, 5);
        assertMatches(col("city").startsWith("C"), 1, 3);
        assertMatches(col("city").endsWith("za"), 2);
        assertMatches(col("city").matches("[Cc]ai.*"), 1, 3, 5);
        assertMatches(col("city").matches("ai"));
    }

    @Test
    void matchesAnyOfSeveralValues() {
        assertMatches(col("city").in("Giza", "cairo"), 2, 5);
        assertMatches(col("age").in(List.of(25, 41.0)), 1, 4);
        assertMatches(col("age").in(25, 41), 1, 4);
        assertMatches(col("age").in());
        assertMatches(col("joined").in("2025-01-01"), 4);
    }

    @Test
    void combinesFilters() {
        Filter old = col("age").gte(30);
        Filter cairo = col("city").eq("Cairo");
        assertMatches(old.and(col("active").eq(false)), 2, 5);
        assertMatches(old.or(cairo), 1, 2, 3, 4, 5);
        assertMatches(old.and(cairo.not()), 2, 5);
        assertMatches(old.or(cairo).not());
        assertMatches(cairo.and(old.not()), 1);
    }

    @Test
    void missingValuesOnlyMatchNullChecks() {
        assertMatches(col("age").isNull(), 3);
        assertMatches(col("age").notNull(), 1, 2, 4, 5);
        assertMatches(col("age").isNull().not(), 1, 2, 4, 5);
        assertMatches(col("age").gt(30).not(), 1, 2, 5);
        assertMatches(col("age").in(25).not(), 2, 4, 5);
        assertMatches(col("score").isNull(), 4, 5);
        assertMatches(col("score").ne(0), 1, 2, 3);
    }

    @Test
    void mixedColumnsCompareValuesOfTheSameKind() {
        assertMatches(col("mixed").eq(1), 1);
        assertMatches(col("mixed").eq("1"), 2);
        assertMatches(col("mixed").ne(1), 2, 3, 4);
        assertMatches(col("mixed").gte(1), 1, 3);
        assertMatches(col("mixed").contains("1"), 1, 2);
    }

    @Test
    void columnsWithoutValuesMatchNothing() {
        DataFrame df = new DataFrame();
        df.addColumn("a", Arrays.asList(null, null));
        assertEquals(0, df.filter(col("a").gt(1)).getColumn("a").size());
        assertEquals(0, df.filter(col("a").gt(1).not()).getColumn("a").size());
    }

    @Test
    void filtersThatDoNotFitTheColumnAreRejected() {
        for (Filter bad : List.of(col("nope").eq(1), col("age").eq("30"), col("city").gt(5), col("active").gt(true),
                col("age").contains("3"), col("joined").gt("01/02/2024"), col("joined").eq(5),
                col("age").gt(1).or(col("age").eq("x")))) {
            assertThrows(IllegalArgumentException.class, () -> people().filter(bad), bad::toString);
        }
        String message = assertThrows(IllegalArgumentException.class, () -> people().filter(col("age").eq("30")))
                .getMessage();
        assertEquals("Column 'age' is INTEGER and can't be used with text '30'", message);
    }

    @Test
    void invalidFiltersFailWhenCreated() {
        assertThrows(IllegalArgumentException.class, () -> col("a").eq(null));
        assertThrows(IllegalArgumentException.class, () -> col("a").gt(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> col("a").in(1, null));
        assertThrows(PatternSyntaxException.class, () -> col("a").matches("["));
    }

    @Test
    void filtersAreReadableAndComparable() {
        Filter filter = col("age").gt(30).and(col("city").in("Cairo", "Giza")).and(col("x").isNull().not());
        assertEquals("(age > 30 and city in ('Cairo', 'Giza') and not (x is null))", filter.toString());
        assertEquals(col("age").gt(30), col("age").gt(30));
        assertNotEquals(col("age").gt(30), col("age").gt(31));
    }
}
