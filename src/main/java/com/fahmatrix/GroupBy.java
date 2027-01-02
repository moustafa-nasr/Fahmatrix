package com.fahmatrix;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Rows of a DataFrame with the same values in some columns, created with
 * {@link DataFrame#groupBy(String...)}.
 */
public final class GroupBy {

    private final Map<String, ColumnData> columns;
    private final Map<String, ColumnData> keys = new LinkedHashMap<>();
    private final int[][] groups; // row positions of each group

    /**
     * Groups the rows, all of them are one group without any column
     * <br>
     * 
     * @param columns  all columns by name
     * @param rowCount number of rows
     * @param names    columns to group by, must exist
     */
    GroupBy(Map<String, ColumnData> columns, int rowCount, List<String> names) {
        this.columns = new LinkedHashMap<>(columns);
        for (String name : names) {
            keys.put(name, columns.get(name));
        }
        this.groups = keys.isEmpty() ? new int[][] { IntStream.range(0, rowCount).toArray() } : findGroups(rowCount);
    }

    /**
     * Collects the rows of each group, in order of appearance.
     */
    private int[][] findGroups(int rowCount) {
        List<ColumnData> keyData = List.copyOf(keys.values());
        Map<Object, Integer> numbers = new HashMap<>();
        int[] groupOfRow = new int[rowCount];
        for (int row = 0; row < rowCount; row++) {
            Integer next = numbers.size();
            Integer existing = numbers.putIfAbsent(Values.toRowKey(keyData, row), next);
            groupOfRow[row] = existing == null ? next : existing;
        }

        int[] sizes = new int[numbers.size()];
        for (int group : groupOfRow) {
            sizes[group]++;
        }
        int[][] result = Arrays.stream(sizes).mapToObj(int[]::new).toArray(int[][]::new);
        int[] filled = new int[sizes.length];
        for (int row = 0; row < rowCount; row++) {
            int group = groupOfRow[row];
            result[group][filled[group]++] = row;
        }
        return result;
    }

    /**
     * Calculate values for each group
     * <br>
     * Example: {@code df.groupBy("city").agg(mean("salary"), count())}, with
     * {@code import static com.fahmatrix.Aggregation.*}
     * <br>
     * 
     * @param aggregations calculations, each one becomes a column
     * @return New DataFrame with one row per group: the columns it was grouped by,
     *         followed by the results
     * @throws IllegalArgumentException if a column does not exist, a calculation does not
     *                                  fit its type, or two columns get the same name
     */
    public DataFrame agg(Aggregation... aggregations) {
        if (aggregations.length == 0) {
            throw new IllegalArgumentException("No aggregation, use count() for the number of rows");
        }
        int[] firstRows = keys.isEmpty() ? new int[0] : Arrays.stream(groups).mapToInt(rows -> rows[0]).toArray();
        Map<String, ColumnData> result = new LinkedHashMap<>();
        keys.forEach((name, data) -> result.put(name, data.select(firstRows)));

        for (Aggregation aggregation : aggregations) {
            ColumnData data = columns.get(aggregation.column());
            if (data == null && !aggregation.column().isEmpty()) {
                throw new IllegalArgumentException("Column '" + aggregation.column()
                        + "' does not exist, available columns: " + columns.keySet());
            }
            if (result.containsKey(aggregation.name())) {
                throw new IllegalArgumentException("There is already a column named '" + aggregation.name()
                        + "', choose another name with as()");
            }
            result.put(aggregation.name(), Aggregator.aggregate(aggregation, data, groups));
        }
        return DataFrame.ofColumns(result, groups.length);
    }

    /**
     * Number of rows in each group
     * <br>
     * 
     * @return New DataFrame with one row per group, and a "count" column
     */
    public DataFrame count() {
        return agg(Aggregation.count());
    }
}
