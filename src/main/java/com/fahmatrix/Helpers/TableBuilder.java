package com.fahmatrix.Helpers;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Collects rows into columns of equal length.
 * <br>
 * Shared by the importers, so that short rows are padded with nulls instead of
 * shifting the values below them, and header names are always unique.
 */
public class TableBuilder {

    private final List<String> names = new ArrayList<>();
    private final Set<String> usedNames = new HashSet<>();
    private final List<List<Object>> columns = new ArrayList<>();
    private int rowCount = 0;
    private int pendingBlankRows = 0;

    /**
     * Constructor with header names
     * <br>
     * 
     * @param headers column names, blank ones are named "Column" + position and
     *                repeated ones get a ".1", ".2" ... suffix
     */
    public TableBuilder(List<String> headers) {
        for (String header : headers) {
            addColumn(header);
        }
    }

    /**
     * Adds a column with a unique name, filled with nulls for the rows added so far.
     */
    private void addColumn(String header) {
        String base = header == null || header.isBlank() ? "Column" + (names.size() + 1) : header;
        String name = base;
        int suffix = 1;
        while (!usedNames.add(name)) {
            name = base + "." + suffix;
            suffix++;
        }
        names.add(name);

        List<Object> values = new ArrayList<>();
        for (int i = 0; i < rowCount; i++) {
            values.add(null);
        }
        columns.add(values);
    }

    /**
     * Number of columns
     * <br>
     * 
     * @return number of columns
     */
    public int columnCount() {
        return columns.size();
    }

    /**
     * Add one row, missing values become null and extra values add new columns
     * <br>
     * 
     * @param row values in column order
     */
    public void addRow(List<?> row) {
        while (columns.size() < row.size()) {
            addColumn(null);
        }
        for (int i = 0; i < columns.size(); i++) {
            columns.get(i).add(i < row.size() ? row.get(i) : null);
        }
        rowCount++;
    }

    /**
     * Add a spreadsheet row. Blank rows between data are kept, blank rows after the
     * last data row and blank cells after the last value are dropped.
     * <br>
     * 
     * @param row   values in column order
     * @param times how many times the row is repeated
     */
    public void addSheetRow(List<?> row, int times) {
        List<?> trimmed = trimTrailingNulls(row);
        if (trimmed.isEmpty()) {
            pendingBlankRows += times;
            return;
        }
        for (; pendingBlankRows > 0; pendingBlankRows--) {
            addRow(List.of());
        }
        for (int i = 0; i < times; i++) {
            addRow(trimmed);
        }
    }

    /**
     * Remove the nulls at the end of a row
     * <br>
     * 
     * @param <T> value type
     * @param row row values
     * @return view of the row without the trailing nulls
     */
    public static <T> List<T> trimTrailingNulls(List<T> row) {
        int size = row.size();
        while (size > 0 && row.get(size - 1) == null) {
            size--;
        }
        return row.subList(0, size);
    }

    /**
     * Get the collected columns
     * <br>
     * 
     * @return columns by name, in order
     */
    public Map<String, List<Object>> getColumns() {
        Map<String, List<Object>> result = new LinkedHashMap<>();
        for (int i = 0; i < names.size(); i++) {
            result.put(names.get(i), columns.get(i));
        }
        return result;
    }

    /**
     * Get the default index
     * <br>
     * 
     * @return row numbers as strings, starting from "0"
     */
    public List<String> getIndex() {
        List<String> index = new ArrayList<>(rowCount);
        for (int i = 0; i < rowCount; i++) {
            index.add(String.valueOf(i));
        }
        return index;
    }
}
