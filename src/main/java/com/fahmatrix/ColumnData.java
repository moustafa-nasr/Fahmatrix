package com.fahmatrix;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;

/**
 * Immutable values of one column. Numbers are stored in primitive arrays, and
 * their objects are created on demand.
 */
abstract class ColumnData {

    /** Whole numbers up to this size are exact when stored as a double. */
    static final long MAX_EXACT_INTEGER = 1L << 53;

    /**
     * Type of the values.
     */
    abstract ColumnType type();

    /**
     * Number of values, including nulls.
     */
    abstract int size();

    /**
     * Value at a position, can be null.
     */
    abstract Object get(int position);

    /**
     * Checks if the value at a position is null.
     */
    abstract boolean isNull(int position);

    /**
     * Copies the values at the given positions, negative ones become null.
     */
    abstract ColumnData select(int[] positions);

    /**
     * The values that are numbers, without NaN.
     */
    abstract DoubleStream numbers();

    /**
     * View of the values as a list, without copying them.
     */
    List<Object> asList() {
        return new AbstractList<>() {
            @Override
            public Object get(int position) {
                return ColumnData.this.get(position);
            }

            @Override
            public int size() {
                return ColumnData.this.size();
            }
        };
    }

    /**
     * Checks that there are no values of another kind, nulls are allowed.
     */
    boolean hasOnlyNumbers() {
        return asList().stream().allMatch(v -> v == null || v instanceof Number);
    }

    /**
     * Number of nulls.
     */
    int nullCount() {
        return (int) IntStream.range(0, size()).filter(this::isNull).count();
    }

    /**
     * Stores the values in the most specific type that keeps all of them unchanged.
     */
    static ColumnData of(List<?> values) {
        return of(values, detectType(values));
    }

    /**
     * Stores values that are known to fit the given type.
     */
    static ColumnData of(List<?> values, ColumnType type) {
        switch (type) {
            case INTEGER:
                return new Integers(values);
            case DECIMAL:
                return new Decimals(values);
            case DATE_TIME:
                return new References(type, values.stream()
                        .map(v -> v instanceof LocalDate date ? date.atStartOfDay() : v)
                        .toArray());
            default:
                return new References(type, values.toArray());
        }
    }

    /**
     * Finds the type that fits all values. Whole numbers fit a decimal column, and
     * dates fit a date and time column.
     */
    private static ColumnType detectType(List<?> values) {
        ColumnType result = null;
        boolean hasLargeInteger = false;
        for (Object value : values) {
            if (value == null) {
                continue;
            }
            ColumnType type = typeOf(value);
            hasLargeInteger |= type == ColumnType.INTEGER && !isExactAsDouble(((Number) value).longValue());
            result = result == null ? type : combine(result, type);
            if (result == ColumnType.MIXED) {
                return result;
            }
        }
        if (result == null) {
            return ColumnType.TEXT;
        }
        return result == ColumnType.DECIMAL && hasLargeInteger ? ColumnType.MIXED : result;
    }

    /**
     * Type that fits the values of both types.
     */
    private static ColumnType combine(ColumnType a, ColumnType b) {
        if (a == b) {
            return a;
        }
        if (a.isNumeric() && b.isNumeric()) {
            return ColumnType.DECIMAL;
        }
        boolean dates = (a == ColumnType.DATE || a == ColumnType.DATE_TIME)
                && (b == ColumnType.DATE || b == ColumnType.DATE_TIME);
        return dates ? ColumnType.DATE_TIME : ColumnType.MIXED;
    }

    /**
     * Type of a single value. Classes without their own type, such as BigDecimal,
     * are kept unchanged in a mixed column.
     */
    private static ColumnType typeOf(Object value) {
        if (value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte) {
            return ColumnType.INTEGER;
        }
        if (value instanceof Double || value instanceof Float) {
            return ColumnType.DECIMAL;
        }
        if (value instanceof String) {
            return ColumnType.TEXT;
        }
        if (value instanceof Boolean) {
            return ColumnType.BOOLEAN;
        }
        if (value instanceof LocalDate) {
            return ColumnType.DATE;
        }
        return value instanceof LocalDateTime ? ColumnType.DATE_TIME : ColumnType.MIXED;
    }

    /**
     * Checks if a whole number keeps its exact value as a double.
     */
    static boolean isExactAsDouble(long value) {
        return value >= -MAX_EXACT_INTEGER && value <= MAX_EXACT_INTEGER;
    }

    /**
     * Positions of the nulls in a list.
     */
    private static BitSet findNulls(List<?> values) {
        BitSet nulls = new BitSet();
        int position = 0;
        for (Object value : values) {
            if (value == null) {
                nulls.set(position);
            }
            position++;
        }
        return nulls;
    }

    /**
     * Nulls at the given positions.
     */
    private static BitSet selectNulls(BitSet nulls, int[] positions) {
        BitSet selected = new BitSet();
        for (int i = 0; i < positions.length; i++) {
            if (positions[i] < 0 || nulls.get(positions[i])) {
                selected.set(i);
            }
        }
        return selected;
    }

    /** INTEGER column. */
    private static final class Integers extends ColumnData {
        private final long[] values;
        private final BitSet nulls;

        /**
         * Copies a list that only has whole numbers and nulls.
         */
        Integers(List<?> source) {
            this.nulls = findNulls(source);
            this.values = new long[source.size()];
            int position = 0;
            for (Object value : source) {
                values[position++] = value == null ? 0 : ((Number) value).longValue();
            }
        }

        /**
         * Uses the given arrays without copying them.
         */
        private Integers(long[] values, BitSet nulls) {
            this.values = values;
            this.nulls = nulls;
        }

        @Override
        ColumnType type() {
            return ColumnType.INTEGER;
        }

        @Override
        boolean isNull(int position) {
            return nulls.get(position);
        }

        @Override
        int nullCount() {
            return nulls.cardinality();
        }

        @Override
        ColumnData select(int[] positions) {
            long[] selected = new long[positions.length];
            for (int i = 0; i < positions.length; i++) {
                if (positions[i] >= 0) {
                    selected[i] = values[positions[i]];
                }
            }
            return new Integers(selected, selectNulls(nulls, positions));
        }

        @Override
        DoubleStream numbers() {
            IntStream positions = IntStream.range(0, values.length);
            return (nulls.isEmpty() ? positions : positions.filter(i -> !nulls.get(i))).mapToDouble(i -> values[i]);
        }

        @Override
        Object get(int position) {
            long value = values[position];
            return nulls.get(position) ? null : (Object) value;
        }

        @Override
        int size() {
            return values.length;
        }
    }

    /** DECIMAL column. */
    private static final class Decimals extends ColumnData {
        private final double[] values;
        private final BitSet nulls;

        /**
         * Copies a list that only has numbers and nulls.
         */
        Decimals(List<?> source) {
            this.nulls = findNulls(source);
            this.values = new double[source.size()];
            int position = 0;
            for (Object value : source) {
                values[position++] = value == null ? 0 : ((Number) value).doubleValue();
            }
        }

        /**
         * Uses the given arrays without copying them.
         */
        private Decimals(double[] values, BitSet nulls) {
            this.values = values;
            this.nulls = nulls;
        }

        @Override
        ColumnType type() {
            return ColumnType.DECIMAL;
        }

        @Override
        boolean isNull(int position) {
            return nulls.get(position);
        }

        @Override
        int nullCount() {
            return nulls.cardinality();
        }

        @Override
        ColumnData select(int[] positions) {
            double[] selected = new double[positions.length];
            for (int i = 0; i < positions.length; i++) {
                if (positions[i] >= 0) {
                    selected[i] = values[positions[i]];
                }
            }
            return new Decimals(selected, selectNulls(nulls, positions));
        }

        @Override
        DoubleStream numbers() {
            IntStream positions = IntStream.range(0, values.length);
            return (nulls.isEmpty() ? positions : positions.filter(i -> !nulls.get(i))).mapToDouble(i -> values[i])
                    .filter(v -> !Double.isNaN(v));
        }

        @Override
        Object get(int position) {
            double value = values[position];
            return nulls.get(position) ? null : (Object) value;
        }

        @Override
        int size() {
            return values.length;
        }
    }

    /** All other columns. */
    private static final class References extends ColumnData {
        private final ColumnType type;
        private final Object[] values;

        /**
         * Uses the given array without copying it.
         */
        References(ColumnType type, Object[] values) {
            this.type = type;
            this.values = values;
        }

        @Override
        ColumnType type() {
            return type;
        }

        @Override
        boolean isNull(int position) {
            return values[position] == null;
        }

        @Override
        ColumnData select(int[] positions) {
            Object[] selected = new Object[positions.length];
            for (int i = 0; i < positions.length; i++) {
                if (positions[i] >= 0) {
                    selected[i] = values[positions[i]];
                }
            }
            return new References(type, selected);
        }

        @Override
        DoubleStream numbers() {
            if (type != ColumnType.MIXED) {
                return DoubleStream.empty();
            }
            return Arrays.stream(values)
                    .filter(Number.class::isInstance)
                    .mapToDouble(v -> ((Number) v).doubleValue())
                    .filter(v -> !Double.isNaN(v));
        }

        @Override
        Object get(int position) {
            return values[position];
        }

        @Override
        int size() {
            return values.length;
        }
    }
}
