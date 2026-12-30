package com.fahmatrix;

import java.util.ArrayList;
import java.util.List;

/** Reads frames back through the public API. */
final class TestData {

    private TestData() {
    }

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
     * All column names, in order.
     */
    static List<String> columnNames(DataFrame df) {
        return df.getColumnNames();
    }
}
