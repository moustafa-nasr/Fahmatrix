package com.fahmatrix.Helpers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

class RowIndexTest {

    @Test
    void behavesLikeAListOfLabels() {
        List<String> labels = List.of("row_0", "row_1", "row_2");
        List<String> index = RowIndex.range("row_", 3);
        assertEquals(labels, index);
        assertEquals(index, labels);
        assertEquals(labels.hashCode(), index.hashCode());
        assertEquals(RowIndex.range("row_", 3), index);
        assertNotEquals(RowIndex.range("row_", 2), index);
        assertNotEquals(RowIndex.range("", 3), index);
        assertEquals(RowIndex.range("", 0), RowIndex.range("row_", 0));
        assertThrows(IndexOutOfBoundsException.class, () -> index.get(3));
    }

    @Test
    void findsLabels() {
        List<String> index = RowIndex.range("row_", 3);
        assertEquals(2, index.indexOf("row_2"));
        for (String missing : List.of("row_3", "row_02", "row_-1", "row_", "2", "row_x")) {
            assertEquals(-1, index.indexOf(missing), missing);
        }
    }
}
