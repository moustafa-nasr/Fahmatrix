package com.fahmatrix;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Finds the matching rows of two DataFrames and combines their columns.
 */
final class Joiner {

    private static final String SUFFIX = "_right";

    private final Map<String, ColumnData> left;
    private final Map<String, ColumnData> right;
    private final List<String> keys;

    /**
     * Joins two sets of columns
     * <br>
     * 
     * @param left  columns of the first DataFrame
     * @param right columns of the second DataFrame
     * @param keys  columns to match, must exist in both
     */
    Joiner(Map<String, ColumnData> left, Map<String, ColumnData> right, List<String> keys) {
        this.left = left;
        this.right = right;
        this.keys = keys;
        for (String key : keys) {
            checkTypes(key, left.get(key), right.get(key));
        }
    }

    /**
     * Different kinds of values never match, which is usually a mistake.
     */
    private static void checkTypes(String key, ColumnData first, ColumnData second) {
        boolean canCompare = first.type() == ColumnType.MIXED || second.type() == ColumnType.MIXED
                || Values.kindOf(first.type()) == Values.kindOf(second.type());
        boolean hasValues = first.nullCount() < first.size() && second.nullCount() < second.size();
        if (!canCompare && hasValues) {
            throw new IllegalArgumentException("Column '" + key + "' is " + first.type() + " in one DataFrame and "
                    + second.type() + " in the other, convert one of them with asType first");
        }
    }

    /** Matching row positions of both sides. */
    private static final class Matches {
        private final IntStream.Builder leftRows = IntStream.builder();
        private final IntStream.Builder rightRows = IntStream.builder(); // -1 without a match
        private int count = 0;

        /**
         * Adds a row of the result.
         */
        private void add(int leftRow, int rightRow) {
            if (count == Integer.MAX_VALUE - 8) {
                throw new IllegalArgumentException("The join has too many rows, the keys are repeated on both sides");
            }
            leftRows.add(leftRow);
            rightRows.add(rightRow);
            count++;
        }
    }

    /**
     * Combine the columns
     * <br>
     * 
     * @param type rows to keep
     * @return New DataFrame with all columns of the first one, followed by the other
     *         columns of the second one
     */
    DataFrame join(JoinType type) {
        Matches matches = findMatches(type);
        int[] leftRows = matches.leftRows.build().toArray();
        int[] rightRows = matches.rightRows.build().toArray();

        Map<String, ColumnData> result = new LinkedHashMap<>();
        left.forEach((name, data) -> result.put(name, data.select(leftRows)));
        for (Map.Entry<String, ColumnData> column : right.entrySet()) {
            if (keys.contains(column.getKey())) {
                continue;
            }
            String name = left.containsKey(column.getKey()) ? column.getKey() + SUFFIX : column.getKey();
            if (result.containsKey(name) || (!name.equals(column.getKey()) && right.containsKey(name))) {
                throw new IllegalArgumentException("Both DataFrames have a column '" + column.getKey()
                        + "' and '" + name + "' is also taken, rename one of them first");
            }
            result.put(name, column.getValue().select(rightRows));
        }
        return DataFrame.ofColumns(result, leftRows.length);
    }

    /**
     * Looks up every row of the first side in the second one.
     */
    private Matches findMatches(JoinType type) {
        List<ColumnData> leftKeys = keys.stream().map(left::get).toList();
        List<ColumnData> rightKeys = keys.stream().map(right::get).toList();

        Map<Object, List<Integer>> rightRows = new HashMap<>();
        for (int row = 0; row < rightKeys.get(0).size(); row++) {
            if (!hasMissingKey(rightKeys, row)) {
                rightRows.computeIfAbsent(Values.toRowKey(rightKeys, row), k -> new ArrayList<>(1)).add(row);
            }
        }

        Matches matches = new Matches();
        for (int row = 0; row < leftKeys.get(0).size(); row++) {
            List<Integer> found = hasMissingKey(leftKeys, row) ? List.of()
                    : rightRows.getOrDefault(Values.toRowKey(leftKeys, row), List.of());
            for (int rightRow : found) {
                matches.add(row, rightRow);
            }
            if (found.isEmpty() && type == JoinType.LEFT) {
                matches.add(row, -1);
            }
        }
        return matches;
    }

    /**
     * Missing values don't match anything, not even each other.
     */
    private static boolean hasMissingKey(List<ColumnData> keyData, int row) {
        return keyData.stream().anyMatch(data -> Values.isMissing(data.get(row)));
    }
}
