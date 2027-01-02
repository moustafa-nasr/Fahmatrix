package com.fahmatrix;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.MalformedInputException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import com.fahmatrix.Exporters.CsvExporter;
import com.fahmatrix.Exporters.JsonExporter;
import com.fahmatrix.Exporters.OdsExporter;
import com.fahmatrix.Exporters.XlsxExporter;
import com.fahmatrix.Helpers.DataSelector;
import com.fahmatrix.Helpers.RowIndex;
import com.fahmatrix.Importers.CsvImporter;
import com.fahmatrix.Importers.JsonImporter;
import com.fahmatrix.Importers.SimpleOdsImporter;
import com.fahmatrix.Importers.SimpleXlsxImporter;

/**
 * DataFrame is the basic object for hadling data
 * <br>
 * <br>
 * Current Features: <br>
 * Select/Add column data <br>
 * Print in System Console <br>
 * Print data Summary <br>
 * Import From CSV/TSV, xlsx, Ods, JSON <br>
 * Export To CSV/TSV, xlsx, Ods, JSON <br>
 * Reverse (transpose) data <br>
 * Select Row/Column by Label or Position <br>
 * Filter By String Opertions (contains, equal, equal ignore case, start with ,
 * end with, regex , not empty, custom String Predicate)
 */
public class DataFrame {

    private Map<String, ColumnData> columns;
    private List<String> index; // never changed in place, so it can be shared

    /**
     * Constructor with empty indexes and columns
     * <br>
     */
    public DataFrame() {
        this.columns = new LinkedHashMap<>();
        this.index = new ArrayList<>();
    }

    /**
     * Constructor with known indexes and empty columns
     * <br>
     * 
     * @param index Array of indexes
     */
    public DataFrame(List<String> index) {
        this.columns = new LinkedHashMap<>();
        this.index = new ArrayList<>(index);
    }

    /**
     * Constructor with known indexes and columns
     * <br>
     * 
     * @param index   Array of indexes
     * @param columns Map of data where key is the column name and the value is
     *                Array of cells data
     */
    public DataFrame(List<String> index, Map<String, List<Object>> columns) {
        this.index = new ArrayList<>(index);
        this.columns = new LinkedHashMap<>(); // keeps the column order
        for (Map.Entry<String, List<Object>> column : columns.entrySet()) {
            ColumnData values = ColumnData.of(column.getValue());
            checkLength(column.getKey(), values);
            this.columns.put(column.getKey(), values);
        }
    }

    /**
     * Creates a DataFrame that shares already checked data.
     */
    private static DataFrame create(List<String> index, Map<String, ColumnData> columns) {
        DataFrame result = new DataFrame();
        result.index = index;
        result.columns = columns;
        return result;
    }

    /**
     * Creates a DataFrame from calculated columns, with new row labels.
     */
    static DataFrame ofColumns(Map<String, ColumnData> columns, int rowCount) {
        return create(RowIndex.range("", rowCount), columns);
    }

    /**
     * Detects the type of each column, keeps the column order.
     */
    private static Map<String, ColumnData> toColumnData(Map<String, List<Object>> columns) {
        Map<String, ColumnData> result = new LinkedHashMap<>();
        columns.forEach((name, data) -> result.put(name, ColumnData.of(data)));
        return result;
    }

    /**
     * All columns must have one value per row.
     */
    private void checkLength(String name, ColumnData data) {
        if (data.size() != index.size()) {
            throw new IllegalArgumentException("Column '" + name + "' has " + data.size()
                    + " values but there are " + index.size() + " rows");
        }
    }

    /**
     * Add column to the end of data table
     * <br>
     * 
     * @param name index name
     * @param data column data (Array of cells data), its type is detected
     * @throws IllegalArgumentException if the number of values is not the number of
     *                                  rows
     */
    public void addColumn(String name, List<Object> data) {
        ColumnData values = ColumnData.of(data);
        // Automatically generate index if empty
        if (index.isEmpty() && columns.isEmpty()) {
            index = RowIndex.range("", values.size());
        }
        checkLength(name, values);
        columns.put(name, values);
    }

    /**
     * Column names, in order
     * <br>
     * 
     * @return a new list with the column names
     */
    public List<String> getColumnNames() {
        return new ArrayList<>(columns.keySet());
    }

    /**
     * Describe the columns: name, type and number of missing values
     * <br>
     * 
     * @return the schema, use toString() to print it
     */
    public Schema schema() {
        List<Schema.Column> described = new ArrayList<>();
        columns.forEach((name, data) -> described.add(new Schema.Column(name, data.type(), data.nullCount())));
        return new Schema(index.size(), described);
    }

    /**
     * Convert a column to another type
     * <br>
     * Text is trimmed, and blank text becomes null. Dates must be in ISO 8601 format
     * like 2024-01-31 or 2024-01-31T10:15
     * <br>
     * 
     * @param name       column name
     * @param type       type to convert to
     * @param nullValues texts that stand for a missing value, ex: "n/a", "-"
     * @return New DataFrame with the converted column
     * @throws IllegalArgumentException if some values don't fit the type without losing
     *                                  information, the message lists them
     */
    public DataFrame asType(String name, ColumnType type, String... nullValues) {
        ColumnData converted = ColumnConverter.convert(name, requireColumn(name), type, Set.of(nullValues));
        Map<String, ColumnData> newColumns = new LinkedHashMap<>(columns);
        newColumns.put(name, converted);
        return create(index, newColumns);
    }

    /**
     * return a new Series Object with data of only one column
     * <br>
     * 
     * @param name column name
     * @return Series data with index
     */
    public Series getColumn(String name) {
        return new Series(requireColumn(name), index);
    }

    /**
     * Returns the values of a column, or throws an exception listing the available
     * columns if it does not exist.
     */
    private ColumnData requireColumn(String name) {
        ColumnData column = columns.get(name);
        if (column == null) {
            throw new IllegalArgumentException(
                    "Column '" + name + "' does not exist, available columns: " + columns.keySet());
        }
        return column;
    }

    /**
     * Select Columns by name
     * <br>
     * this method assumes you selected all rows
     * <br>
     * 
     * @param columnLabels Basic String Array (String[]) for column names
     * @return New Dataframe with only the selected data
     */
    public DataFrame getColumnsByLabel(String... columnLabels) {
        return getByLabels(new String[0], columnLabels);
    }

    /**
     * Select certains columns position
     * <br>
     * 
     * @param columnIndices Basic Integer Array (int[]) for columns position
     * @return New Dataframe with only the selected datas
     */
    public DataFrame getColumnsByPosition(int... columnIndices) {
        return getByPositions(new int[0], columnIndices);
    }

    /**
     * Copies the rows at the given positions, with their labels.
     */
    private DataFrame selectRows(int[] positions) {
        Map<String, ColumnData> newColumns = new LinkedHashMap<>();
        columns.forEach((name, data) -> newColumns.put(name, data.select(positions)));
        return create(selectLabels(positions), newColumns);
    }

    /**
     * Labels of the rows at the given positions.
     */
    private List<String> selectLabels(int[] positions) {
        if (index instanceof RowIndex numbered) {
            return numbered.select(positions);
        }
        List<String> labels = new ArrayList<>(positions.length);
        for (int position : positions) {
            labels.add(index.get(position));
        }
        return labels;
    }

    /**
     * Return the first 5 rows as DataFrame Object
     * <br>
     * 
     * @return first 5 rows
     */
    public DataFrame head() {
        return head(5);
    }

    /**
     * Return the first n rows as DataFrame Object
     * <br>
     * 
     * @param n the max number of rows to return
     * @return rows
     */
    public DataFrame head(int n) {
        return selectRows(IntStream.range(0, Math.max(0, Math.min(n, index.size()))).toArray());
    }

    /**
     * Return the last 5 rows as DataFrame Object
     * <br>
     * 
     * @return last 5 rows
     */
    public DataFrame tail() {
        return tail(5);
    }

    /**
     * Return the last n rows as DataFrame Object
     * <br>
     * 
     * @param n the max number of rows to return
     * @return rows
     */
    public DataFrame tail(int n) {
        int rows = Math.max(0, Math.min(n, index.size()));
        return selectRows(IntStream.range(index.size() - rows, index.size()).toArray());
    }

    /**
     * Reverse Rows and Columns
     * <br>
     * 
     * @return new DataFrame with transposed data
     */
    public DataFrame transpose() {
        DataFrame transposed = new DataFrame();
        if (columns.isEmpty())
            return transposed;

        // Create new index from original column names
        List<String> newIndex = new ArrayList<>(columns.keySet());

        // Determine number of rows in original (use first column's size)
        int numRows = index.size();

        // Create transposed columns (original rows become columns)
        for (int i = 0; i < numRows; i++) {
            String colName = index.get(i);
            List<Object> newColumn = new ArrayList<>();

            // Add all values from this original row
            for (ColumnData originalColumn : columns.values()) {
                newColumn.add(originalColumn.get(i));
            }

            transposed.addColumn(colName, newColumn);
        }

        // Set the new index (original column names)
        transposed.index = newIndex;

        return transposed;
    }

    /**
     * Select Cell by row and column name
     * <br>
     * 
     * @param rowLabel row name
     * @param colLabel column name
     * @return Object for cell value (String, Float, Double)
     */
    public Object getByLabel(String rowLabel, String colLabel) {
        int rowIdx = index.indexOf(rowLabel);
        if (rowIdx == -1)
            throw new IllegalArgumentException("Row label not found");
        ColumnData column = columns.get(colLabel);
        if (column == null)
            throw new IllegalArgumentException("Column label not found");
        return column.get(rowIdx);
    }

    /**
     * Select Rows by name
     * <br>
     * this method assumes you selected all columns
     * <br>
     * 
     * @param rowLabels Basic String Array (String[]) for rows name
     * @return New Dataframe with only the selected data
     */
    public DataFrame getRowsByLabel(String... rowLabels) {
        return getByLabels(rowLabels, columns.keySet().toArray(new String[0]));
    }

    /**
     * Select certains rows and columns by name
     * <br>
     * these names are not Excel A1,B1 names.
     * <br>
     * 
     * @param rowLabels Basic String Array (String[]) for row names
     * @param colLabels Basic String Array (String[]) for column names
     * @return New Dataframe with only the selected data
     */
    public DataFrame getByLabels(String[] rowLabels, String[] colLabels) {
        Map<String, ColumnData> newColumns = new LinkedHashMap<>();
        for (String label : colLabels) {
            ColumnData data = columns.get(label);
            if (data != null) {
                newColumns.put(label, data);
            }
        }
        DataFrame selected = create(index, newColumns);
        return rowLabels.length == 0 ? selected : selected.selectRows(findRows(rowLabels));
    }

    /**
     * Positions of the rows with the given labels, unknown labels are skipped.
     */
    private int[] findRows(String[] labels) {
        if (labels.length == 1 || (index instanceof RowIndex numbered && numbered.isRange())) {
            return Arrays.stream(labels).mapToInt(index::indexOf).filter(row -> row >= 0).toArray();
        }
        Map<String, Integer> positions = new HashMap<>();
        for (int i = 0; i < index.size(); i++) {
            positions.putIfAbsent(index.get(i), i);
        }
        return Arrays.stream(labels).filter(positions::containsKey).mapToInt(positions::get).toArray();
    }

    /**
     * Select Cell by row and column positions
     * <br>
     * 
     * @param rowIdx row position
     * @param colIdx column position
     * @return Object for cell value (String, Float, Double)
     */
    public Object getByPosition(int rowIdx, int colIdx) {
        if (rowIdx < 0 || rowIdx >= index.size())
            throw new IndexOutOfBoundsException("Row index out of bounds");
        String colName = new ArrayList<>(columns.keySet()).get(colIdx);
        return columns.get(colName).get(rowIdx);
    }

    /**
     * Select certains rows position
     * <br>
     * 
     * @param rowIndices Basic Integer Array (int[]) for row positions
     * @return New Dataframe with only the selected data
     */
    public DataFrame getRowsByPosition(int... rowIndices) {
        return getByPositions(rowIndices, IntStream.range(0, columns.size()).toArray());
    }

    /**
     * Select certains rows and columns by position
     * <br>
     * 
     * @param rowIndices Basic Integer Array (int[]) for row positions
     * @param colIndices Basic Integer Array (int[]) for column positions
     * @return New Dataframe with only the selected data
     */
    public DataFrame getByPositions(int[] rowIndices, int[] colIndices) {
        // Get column names in order
        List<String> columnNames = getColumnNames();
        Map<String, ColumnData> newColumns = new LinkedHashMap<>();
        for (int colIdx : colIndices) {
            if (colIdx >= 0 && colIdx < columnNames.size()) {
                String colName = columnNames.get(colIdx);
                newColumns.put(colName, columns.get(colName));
            }
        }
        DataFrame selected = create(index, newColumns);
        return rowIndices.length == 0 ? selected
                : selected.selectRows(Arrays.stream(rowIndices).filter(i -> i >= 0 && i < index.size()).toArray());
    }

    /**
     * Select the rows that match a filter
     * <br>
     * Example: {@code df.filter(col("age").gt(30).and(col("city").eq("Cairo")))}, with
     * {@code import static com.fahmatrix.Filter.col}
     * <br>
     * 
     * @param filter condition, see {@link Filter}
     * @return New DataFrame with only the matching rows
     * @throws IllegalArgumentException if a column does not exist, or its type does not
     *                                  fit the filter
     */
    public DataFrame filter(Filter filter) {
        return selectRows(new FilterEvaluator(this::requireColumn, index.size()).findRows(filter));
    }

    /**
     * Sort the rows from the smallest to the largest value
     * <br>
     * Rows with equal values keep their order, and missing values are last
     * <br>
     * 
     * @param columnNames columns to sort by, the first one is the most important
     * @return New DataFrame with the sorted rows
     */
    public DataFrame sortBy(String... columnNames) {
        return sortBy(Arrays.stream(columnNames).map(SortKey::asc).toArray(SortKey[]::new));
    }

    /**
     * Sort the rows by one column
     * <br>
     * Rows with equal values keep their order, and missing values are last
     * <br>
     * 
     * @param columnName column to sort by
     * @param order      direction
     * @return New DataFrame with the sorted rows
     */
    public DataFrame sortBy(String columnName, SortOrder order) {
        return sortBy(new SortKey(columnName, order));
    }

    /**
     * Sort the rows by columns with different directions
     * <br>
     * Example: {@code df.sortBy(SortKey.asc("city"), SortKey.desc("age"))}
     * <br>
     * Rows with equal values keep their order, and missing values are last
     * <br>
     * 
     * @param keys columns to sort by, the first one is the most important
     * @return New DataFrame with the sorted rows
     * @throws IllegalArgumentException if a column has values that can't be compared with
     *                                  each other, such as numbers and text
     */
    public DataFrame sortBy(SortKey... keys) {
        if (keys.length == 0) {
            throw new IllegalArgumentException("No column to sort by");
        }
        Comparator<Integer> comparator = createRowComparator(keys[0]);
        for (int i = 1; i < keys.length; i++) {
            comparator = comparator.thenComparing(createRowComparator(keys[i]));
        }
        Integer[] rows = IntStream.range(0, index.size()).boxed().toArray(Integer[]::new);
        Arrays.sort(rows, comparator);
        return selectRows(Arrays.stream(rows).mapToInt(Integer::intValue).toArray());
    }

    /**
     * Compares two row positions by the values of one column.
     */
    private Comparator<Integer> createRowComparator(SortKey key) {
        ColumnData data = requireColumn(key.column());
        if (data.type() == ColumnType.MIXED
                && !data.hasOnlyNumbers()) {
            throw new IllegalArgumentException("Column '" + key.column()
                    + "' has values of different types and can't be sorted, convert it with asType first");
        }
        int direction = key.order() == SortOrder.ASC ? 1 : -1;
        return (a, b) -> {
            Object first = data.get(a);
            Object second = data.get(b);
            boolean firstMissing = Values.isMissing(first);
            boolean secondMissing = Values.isMissing(second);
            if (firstMissing || secondMissing) {
                return Boolean.compare(firstMissing, secondMissing);
            }
            return direction * Integer.signum(Values.compare(first, second));
        };
    }

    /**
     * Group the rows with the same values in some columns
     * <br>
     * Example: {@code df.groupBy("city").agg(mean("salary"), count())}, with
     * {@code import static com.fahmatrix.Aggregation.*}
     * <br>
     * Groups are in order of appearance. Rows with missing values are also a group
     * <br>
     * 
     * @param columnNames columns to group by
     * @return the groups, call agg() or count() to get a DataFrame
     */
    public GroupBy groupBy(String... columnNames) {
        if (columnNames.length == 0) {
            throw new IllegalArgumentException("No column to group by, use agg() for all rows");
        }
        for (String name : columnNames) {
            requireColumn(name);
        }
        return new GroupBy(columns, index.size(), Arrays.asList(columnNames));
    }

    /**
     * Calculate values for all rows
     * <br>
     * Example: {@code df.agg(sum("price"), count())}
     * <br>
     * 
     * @param aggregations calculations, each one becomes a column
     * @return New DataFrame with a single row
     */
    public DataFrame agg(Aggregation... aggregations) {
        return new GroupBy(columns, index.size(), List.of()).agg(aggregations);
    }

    /**
     * Add the columns of another DataFrame to the rows that have a match in both
     * <br>
     * 
     * @param other       second DataFrame
     * @param columnNames columns to match, must exist in both
     * @return New DataFrame, see {@link #join(DataFrame, JoinType, String...)}
     */
    public DataFrame join(DataFrame other, String... columnNames) {
        return join(other, JoinType.INNER, columnNames);
    }

    /**
     * Add the columns of another DataFrame
     * <br>
     * A row with several matches is repeated for each of them. Missing values never
     * match. If both have another column with the same name, the one of the second
     * DataFrame gets the suffix "_right"
     * <br>
     * 
     * @param other       second DataFrame
     * @param type        rows to keep
     * @param columnNames columns to match, must exist in both. Use renameColumn first if
     *                    they have different names
     * @return New DataFrame with new row labels
     * @throws IllegalArgumentException if a column does not exist, or has different types
     *                                  that can't be compared
     */
    public DataFrame join(DataFrame other, JoinType type, String... columnNames) {
        if (columnNames.length == 0) {
            throw new IllegalArgumentException("No column to join on");
        }
        for (String name : columnNames) {
            requireColumn(name);
            other.requireColumn(name);
        }
        return new Joiner(columns, other.columns, Arrays.asList(columnNames)).join(type);
    }

    /**
     * Rename a column, it keeps its position
     * <br>
     * 
     * @param oldName current name
     * @param newName new name
     * @return New DataFrame with the renamed column
     * @throws IllegalArgumentException if the column does not exist, or the new name is
     *                                  taken
     */
    public DataFrame renameColumn(String oldName, String newName) {
        requireColumn(oldName);
        if (!oldName.equals(newName) && columns.containsKey(newName)) {
            throw new IllegalArgumentException("There is already a column named '" + newName + "'");
        }
        Map<String, ColumnData> newColumns = new LinkedHashMap<>();
        columns.forEach((name, data) -> newColumns.put(name.equals(oldName) ? newName : name, data));
        return create(index, newColumns);
    }

    /**
     * Remove the rows with a null
     * <br>
     * 
     * @param columnNames columns to check, all of them if none is given
     * @return New DataFrame without these rows
     */
    public DataFrame dropNulls(String... columnNames) {
        List<String> names = columnNames.length == 0 ? getColumnNames() : Arrays.asList(columnNames);
        List<ColumnData> checked = names.stream().map(this::requireColumn).toList();
        return selectRows(IntStream.range(0, index.size())
                .filter(row -> checked.stream().noneMatch(data -> data.isNull(row)))
                .toArray());
    }

    /**
     * Replace the nulls of a column
     * <br>
     * 
     * @param columnName column name
     * @param value      replacement, must fit the column type. Dates can also be ISO 8601
     *                   text
     * @return New DataFrame with the filled column
     * @throws IllegalArgumentException if the value does not fit the column type
     */
    public DataFrame fillNulls(String columnName, Object value) {
        ColumnData data = requireColumn(columnName);
        if (Values.isMissing(value)) {
            throw new IllegalArgumentException("Can't fill column '" + columnName + "' with a missing value");
        }
        int nullCount = data.nullCount();
        // TEXT is only the default of a column without any value, take the type of the replacement
        boolean isEmpty = data.type() == ColumnType.TEXT && nullCount == data.size();
        Object fitted = isEmpty ? value : Values.fitToColumn(columnName, data.type(), value);
        if (data.type() == ColumnType.INTEGER && !(fitted instanceof Long)
                || data.type() == ColumnType.DATE && !(fitted instanceof LocalDate)) {
            throw new IllegalArgumentException("Column '" + columnName + "' is " + data.type() + ", " + value
                    + " does not fit. Convert the column with asType first");
        }
        if (nullCount == 0) {
            return create(index, new LinkedHashMap<>(columns));
        }

        List<Object> filled = new ArrayList<>(data.asList());
        filled.replaceAll(v -> v == null ? fitted : v);
        Map<String, ColumnData> newColumns = new LinkedHashMap<>(columns);
        newColumns.put(columnName, isEmpty ? ColumnData.of(filled) : ColumnData.of(filled, data.type()));
        return create(index, newColumns);
    }

    /**
     * Filters rows where the specified column contains the given substring
     * 
     * @param columnName the name of the column to filter
     * @param substring  the substring to search for
     * @return New Dataframe with only the selected data
     */
    public DataFrame filterContains(String columnName, String substring) {
        return filterRows(columnName, value -> value != null && value.toString().contains(substring));
    }

    /**
     * Filters rows where the specified column equals the given value
     * (case-sensitive)
     * 
     * @param columnName the name of the column to filter
     * @param value      the value to match exactly
     * @return New Dataframe with only the selected data
     */
    public DataFrame filterEquals(String columnName, String value) {
        return filterRows(columnName, cell -> value == null || cell == null
                ? value == cell
                : value.equals(cell.toString()));
    }

    /**
     * Filters rows where the specified column equals the given value
     * (case-insensitive)
     * 
     * @param columnName the name of the column to filter
     * @param value      the value to match (ignoring case)
     * @return New Dataframe with only the selected data
     */
    public DataFrame filterEqualsIgnoreCase(String columnName, String value) {
        return filterRows(columnName, cell -> value == null || cell == null
                ? value == cell
                : value.equalsIgnoreCase(cell.toString()));
    }

    // Additional helper method for more flexible string filtering
    /**
     * Filters rows based on a custom string predicate
     * 
     * @param columnName the name of the column to filter
     * @param predicate  a function that takes a string and returns true if the row
     *                   should be included
     * @return New Dataframe with only the selected data
     */
    public DataFrame filterByStringPredicate(String columnName, Predicate<String> predicate) {
        return filterRows(columnName, value -> value != null && predicate.test(value.toString()));
    }

    /**
     * Shared by all filters. Copies the rows whose value in the given column matches,
     * keeping the column order and the row labels.
     */
    private DataFrame filterRows(String columnName, Predicate<Object> predicate) {
        ColumnData columnData = requireColumn(columnName);
        return selectRows(IntStream.range(0, columnData.size())
                .filter(i -> predicate.test(columnData.get(i)))
                .toArray());
    }

    /**
     * Filter rows where the specified column starts with the given prefix
     * <br>
     * 
     * @param columnName the name of the column to filter
     * @param prefix     the prefix to match
     * @return New Dataframe with only the selected data
     */
    public DataFrame filterStartsWith(String columnName, String prefix) {
        return filterByStringPredicate(columnName, s -> s.startsWith(prefix));
    }

    /**
     * Filter rows where the specified column ends with the given suffix
     * <br>
     * 
     * @param columnName the name of the column to filter
     * @param suffix     the suffix to match
     * @return New Dataframe with only the selected data
     */
    public DataFrame filterEndsWith(String columnName, String suffix) {
        return filterByStringPredicate(columnName, s -> s.endsWith(suffix));
    }

    /**
     * Filter rows where the specified column matches the given regex pattern
     * <br>
     * 
     * @param columnName the name of the column to filter
     * @param regex      the regular expression pattern to match
     * @return New Dataframe with only the selected data
     */
    public DataFrame filterRegex(String columnName, String regex) {
        return filterByStringPredicate(columnName, s -> s.matches(regex));
    }

    /**
     * Filter rows where the specified column is not null and not empty
     * <br>
     * 
     * @param columnName the name of the column to filter
     * @return New Dataframe with only the selected data
     */
    public DataFrame filterNotEmpty(String columnName) {
        return filterByStringPredicate(columnName, s -> s != null && !s.trim().isEmpty());
    }

    /**
     * Select using builder pattern
     * <br>
     * use like that example <br>
     * select().rows(new int[]{1,2,3}).columns(new int[]{1,2,3}).get() <br>
     * or <br>
     * select().rows(new String[]{"row1","row2","row3"}).columns(new
     * String[]{"column1","column2","column3"}).get()
     * <br>
     * 
     * @return Selection Builder Object
     */
    public DataSelector select() {
        return new DataSelector(this);
    }

    /**
     * Pretty Print in System Console
     * <br>
     */
    public void print() {
        if (columns == null || index == null || columns.isEmpty() || index.isEmpty()) {
            System.out.println("Empty DataFrame");
            return;
        }

        // Print header
        System.out.print("Index\t");
        for (String colName : columns.keySet()) {
            System.out.print("| " + colName + "\t");
        }
        System.out.println();

        // Print separator line
        System.out.print("--------");
        for (int i = 0; i < columns.size(); i++) {
            System.out.print("+-------");
        }
        System.out.println();

        // Print each row
        for (int i = 0; i < index.size(); i++) {
            System.out.print(index.get(i) + "\t");

            for (ColumnData column : columns.values()) {
                // Safe access with bounds checking
                String value = (i < column.size()) ? String.valueOf(column.get(i)) : "null";
                System.out.print("| " + value + "\t");
            }
            System.out.println();
        }
        System.out.println();
    }

    /**
     * Pretty Print Data Summary in System Console
     * <br>
     * 
     */
    public void describe() {
        if (columns.isEmpty()) {
            System.out.println("Empty DataFrame");
            return;
        }

        System.out.println("DataFrame Description:");
        System.out.println("|\t| " + String.join("\t| ", columns.keySet()) + "\t");
        String separator = "+-------".repeat(columns.size() + 1);
        System.out.println(separator);

        printStatistic("Count", separator, series -> OptionalDouble.of(series.count()));
        printStatistic("Min ", separator, Series::min);
        printStatistic("Max ", separator, Series::max);
        printStatistic("Sum ", separator, Series::sum);
        printStatistic("Mean ", separator, Series::mean);
        printStatistic("Stdev", separator, Series::stdDev);
        printStatistic("25%", separator, Series::quantile25);
        printStatistic("50%", separator, Series::median);
        printStatistic("75%", separator, Series::quantile75);
    }

    /**
     * Prints one line of describe(), with "-" for columns without numbers.
     */
    private void printStatistic(String label, String separator, Function<Series, OptionalDouble> statistic) {
        StringBuilder line = new StringBuilder("| ").append(label).append('\t');
        for (String name : columns.keySet()) {
            OptionalDouble result = statistic.apply(getColumn(name));
            line.append("| ");
            if (result.isEmpty()) {
                line.append('-');
            } else if ("Count".equals(label)) {
                line.append((long) result.getAsDouble());
            } else {
                line.append(result.getAsDouble());
            }
            line.append('\t');
        }
        System.out.println(line);
        System.out.println(separator);
    }

    /**
     * Read , Parse and save the CSV file<br>
     * Make sure the file is found before calling. And it has a proper CSV/TSV
     * format <br>
     * All data are saved in the same object no need to create a new one <br>
     * <br>
     * Note: it replace any old data <br>
     * <br>
     * 
     * @param filePath CSV file path
     * @return the same object after saving data (this)
     * @throws UncheckedIOException if the file can't be read or is malformed, the old
     *                              data is kept
     */
    public DataFrame readCSV(String filePath) {
        try {
            CsvImporter csvObject = new CsvImporter();
            csvObject.readCSV(filePath);
            columns = toColumnData(csvObject.getColumns());
            index = csvObject.getIndex();
        } catch (Exception e) {
            throw ioError("read", filePath, e);
        }
        return this;
    }

    /**
     * Exports data to a csv file<br>
     * It useds default delimiter "," and hasQoutes is set to true
     * <br>
     * 
     * @param filePath full file path to save ex:
     *                 ".\\examples\\exampleFiles\\customers-edited.csv"
     */
    public void writeCSV(String filePath) {
        writeCSV(filePath, ',', true);
    }

    /**
     * Exports data to a csv file<br>
     * <br>
     * 
     * @param filePath  full file path to save ex:
     *                  ".\\examples\\exampleFiles\\customers-edited.csv"
     * @param delimiter the csv value delimter ex: ',' or ';' or '|'
     * @param hasQuotes either wrap the values within qoutes or not
     */
    public void writeCSV(String filePath, char delimiter, boolean hasQuotes) {
        try {
            CsvExporter csvExporter = new CsvExporter(filePath, delimiter, hasQuotes);
            csvExporter.saveCSV(toLists());
        } catch (Exception e) {
            throw ioError("write", filePath, e);
        }
    }

    /**
     * Read , Parse and save the Microsoft Excel SpreadSheet xlsx file<br>
     * Make sure the file is found before calling. <br>
     * All data are saved in the same object no need to create a new one <br>
     * <br>
     * Note: it replace any old data <br>
     * <br>
     * 
     * @param filePath xlsx file path
     * @return the same object after saving data (this)
     * @throws UncheckedIOException if the file can't be read or is malformed, the old
     *                              data is kept
     */
    public DataFrame readXlsx(String filePath) {
        try {
            SimpleXlsxImporter xlsxObject = new SimpleXlsxImporter();
            xlsxObject.readExcel(filePath);
            columns = toColumnData(xlsxObject.getColumns());
            index = xlsxObject.getIndex();
        } catch (Exception e) {
            throw ioError("read", filePath, e);
        }
        return this;
    }

    /**
     * Exports data to a Microsoft Excel SpreadSheet xlsx file<br>
     * The data is in the default sheet with name "sheet1"
     * <br>
     * 
     * @param filePath full file path to save ex:
     *                 ".\\examples\\exampleFiles\\small_data.xlsx"
     */
    public void writeXlsx(String filePath) {
        try {
            XlsxExporter xlsxExporter = new XlsxExporter(filePath);
            xlsxExporter.saveXLSX(toLists());
        } catch (Exception e) {
            throw ioError("write", filePath, e);
        }
    }

    /**
     * Read , Parse and save ODS (OpenDocument Spreadsheet) file<br>
     * Make sure the file is found before calling. <br>
     * All data are saved in the same object no need to create a new one <br>
     * <br>
     * Note: it replace any old data <br>
     * <br>
     * 
     * @param filePath ods file path
     * @return the same object after saving data (this)
     * @throws UncheckedIOException if the file can't be read or is malformed, the old
     *                              data is kept
     */
    public DataFrame readOds(String filePath) {
        try {
            SimpleOdsImporter odsObject = new SimpleOdsImporter();
            odsObject.readOds(filePath);
            columns = toColumnData(odsObject.getColumns());
            index = odsObject.getIndex();
        } catch (Exception e) {
            throw ioError("read", filePath, e);
        }
        return this;
    }

    /**
     * Exports data to an ODS (OpenDocument Spreadsheet) file<br>
     * The data is in the default sheet with name "sheet1"
     * <br>
     * 
     * @param filePath full file path to save ex:
     *                 ".\\examples\\exampleFiles\\small_data.ods"
     */
    public void writeOds(String filePath) {
        try {
            OdsExporter odsExporter = new OdsExporter(filePath);
            odsExporter.saveODS(toLists());
        } catch (Exception e) {
            throw ioError("write", filePath, e);
        }
    }

    /**
     * Read , Parse and save the JSON file<br>
     * Make sure the file is found before calling. And it has a proper JSON format
     * <br>
     * All data are saved in the same object no need to create a new one <br>
     * <br>
     * Note: it replace any old data <br>
     * Note: it supports simple JSON data. (no nesting) <br>
     * <br>
     * example of JSON data.
     * [
     * {"age": 25, "name": "Alice"},
     * {"age": 30, "name": "Bob"},
     * {"age": 35, "name": "Charlie"}
     * ]
     * <br>
     * 
     * @param filePath JSON file path
     * @return the same object after saving data (this)
     * @throws UncheckedIOException if the file can't be read or is malformed, the old
     *                              data is kept
     */
    public DataFrame readJson(String filePath) {
        try {
            JsonImporter jsonObject = new JsonImporter();
            jsonObject.readJSON(filePath);
            columns = toColumnData(jsonObject.getColumns());
            index = jsonObject.getIndex();
        } catch (Exception e) {
            throw ioError("read", filePath, e);
        }
        return this;
    }

    /**
     * Exports data to a JSON txt file<br>
     * <br>
     * 
     * @param filePath full file path to save ex:
     *                 ".\\examples\\exampleFiles\\small_data.json"
     */
    public void writeJson(String filePath) {
        try {
            JsonExporter jsonExporter = new JsonExporter(filePath);
            jsonExporter.saveJSON(toLists());
        } catch (Exception e) {
            throw ioError("write", filePath, e);
        }
    }

    /**
     * Views of the columns as lists, for the exporters.
     */
    private Map<String, List<Object>> toLists() {
        Map<String, List<Object>> lists = new LinkedHashMap<>();
        columns.forEach((name, data) -> lists.put(name, data.asList()));
        return lists;
    }

    /**
     * Wraps a read or write failure, adding the file path to the message.
     */
    private static UncheckedIOException ioError(String action, String filePath, Exception cause) {
        String message = "Failed to " + action + " '" + filePath + "': "
                + (cause instanceof MalformedInputException ? "the file is not valid UTF-8" : cause.toString());
        return new UncheckedIOException(message,
                cause instanceof IOException io ? io : new IOException(cause));
    }

    // Add more operations as needed
}