package com.fahmatrix;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class SeriesTest {

    private final Series series = new Series(Arrays.asList(4, 1, null, 3L, 2.0), List.of("a", "b", "c", "d", "e"));

    @Test
    void statisticsIgnoreNulls() {
        assertEquals(4, series.count());
        assertEquals(1, series.min().getAsDouble());
        assertEquals(4, series.max().getAsDouble());
        assertEquals(10, series.sum().getAsDouble());
        assertEquals(2.5, series.mean().getAsDouble());
        assertEquals(2.5, series.median().getAsDouble());
        assertEquals(1.75, series.quantile25().getAsDouble());
        assertEquals(3.25, series.quantile75().getAsDouble());
    }

    @Test
    void stdDevIsThePopulationStandardDeviation() {
        assertEquals(Math.sqrt(1.25), series.stdDev().getAsDouble(), 1e-12);
    }

    @Test
    void statisticsOfTextAreEmpty() {
        Series text = new Series(List.of("x"), List.of("0"));
        assertTrue(text.mean().isEmpty());
        assertTrue(text.median().isEmpty());
        assertTrue(text.stdDev().isEmpty());
    }

    @Test
    void looksUpByPositionAndLabel() {
        assertEquals(3.0, series.get(3)); // whole numbers fit a decimal column
        assertEquals(3.0, series.get("d"));
        assertNull(series.get("missing"));
    }
}
