package com.fahmatrix;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Calculates one aggregation for every group.
 */
final class Aggregator {

    /**
     * Only static methods.
     */
    private Aggregator() {
    }

    /**
     * Calculate the result column
     * <br>
     * 
     * @param aggregation calculation
     * @param data        values of its column, ignored when counting rows
     * @param groups      row positions of each group
     * @return one value per group
     */
    static ColumnData aggregate(Aggregation aggregation, ColumnData data, int[][] groups) {
        Aggregation.Function function = aggregation.function();
        boolean countRows = aggregation.column().isEmpty();
        if (!countRows && data.nullCount() < data.size()) {
            checkType(aggregation, data);
        }

        List<Object> results = new ArrayList<>(groups.length);
        for (int[] rows : groups) {
            results.add(countRows ? (Object) (long) rows.length : calculate(function, data, rows));
        }
        return ColumnData.of(results, resultType(function, countRows ? ColumnType.INTEGER : data.type()));
    }

    /**
     * Rejects columns that the calculation can't be used with.
     */
    private static void checkType(Aggregation aggregation, ColumnData data) {
        Aggregation.Function function = aggregation.function();
        boolean isCount = function == Aggregation.Function.COUNT || function == Aggregation.Function.COUNT_DISTINCT;
        boolean onlyNumbers = data.type().isNumeric() || (data.type() == ColumnType.MIXED && data.hasOnlyNumbers());
        boolean fits = isCount || onlyNumbers || (!function.needsNumbers() && data.type() != ColumnType.MIXED);
        if (!fits) {
            throw new IllegalArgumentException(function + " can't be used with column '" + aggregation.column()
                    + "', its type is " + data.type());
        }
    }

    /**
     * Type of the result, so that it does not depend on the values.
     */
    private static ColumnType resultType(Aggregation.Function function, ColumnType type) {
        switch (function) {
            case COUNT:
            case COUNT_DISTINCT:
                return ColumnType.INTEGER;
            case MIN:
            case MAX:
                return type;
            case SUM:
                return type == ColumnType.INTEGER ? type : ColumnType.DECIMAL;
            default:
                return ColumnType.DECIMAL;
        }
    }

    /**
     * Calculates the result of one group.
     */
    private static Object calculate(Aggregation.Function function, ColumnData data, int[] rows) {
        switch (function) {
            case COUNT:
                return Arrays.stream(rows).filter(row -> !Values.isMissing(data.get(row))).count();
            case COUNT_DISTINCT:
                return countDistinct(data, rows);
            case MIN:
                return findExtreme(data, rows, -1);
            case MAX:
                return findExtreme(data, rows, 1);
            case SUM:
                return data.type() == ColumnType.INTEGER ? sumExactly(data, rows) : calculateNumber(function, data, rows);
            default:
                return calculateNumber(function, data, rows);
        }
    }

    /**
     * Number of different values.
     */
    private static long countDistinct(ColumnData data, int[] rows) {
        Set<Object> distinct = new HashSet<>();
        for (int row : rows) {
            Object value = data.get(row);
            if (!Values.isMissing(value)) {
                distinct.add(Values.toKey(value));
            }
        }
        return distinct.size();
    }

    /**
     * Smallest (direction -1) or largest (direction 1) value, or null.
     */
    private static Object findExtreme(ColumnData data, int[] rows, int direction) {
        Object result = null;
        for (int row : rows) {
            Object value = data.get(row);
            if (!Values.isMissing(value)
                    && (result == null || Integer.signum(Values.compare(value, result)) == direction)) {
                result = value;
            }
        }
        return result;
    }

    /**
     * Sum of whole numbers without rounding, or null.
     */
    private static Object sumExactly(ColumnData data, int[] rows) {
        long sum = 0;
        boolean hasValue = false;
        for (int row : rows) {
            if (!data.isNull(row)) {
                try {
                    sum = Math.addExact(sum, (Long) data.get(row));
                } catch (ArithmeticException e) {
                    throw new ArithmeticException("Sum is too large for a whole number, convert the column to DECIMAL");
                }
                hasValue = true;
            }
        }
        return hasValue ? (Object) sum : null;
    }

    /**
     * Calculations with decimals, or null without any value.
     */
    private static Object calculateNumber(Aggregation.Function function, ColumnData data, int[] rows) {
        double[] numbers = data.select(rows).numbers().toArray();
        if (numbers.length == 0) {
            return null;
        }
        double sum = Arrays.stream(numbers).sum();
        double mean = sum / numbers.length;
        switch (function) {
            case SUM:
                return sum;
            case MEAN:
                return mean;
            case MEDIAN:
                Arrays.sort(numbers);
                int middle = numbers.length / 2;
                return numbers.length % 2 == 1 ? numbers[middle] : (numbers[middle - 1] + numbers[middle]) / 2;
            default:
                double squares = Arrays.stream(numbers).map(v -> (v - mean) * (v - mean)).sum();
                return Math.sqrt(squares / numbers.length);
        }
    }
}
