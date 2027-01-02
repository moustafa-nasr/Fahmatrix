package com.fahmatrix;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Compares and checks single values.
 */
final class Values {

    /** Values can only be ordered against values of the same kind. */
    enum Kind {
        NUMBER, TEXT, BOOLEAN, DATE, OTHER
    }

    /**
     * Only static methods.
     */
    private Values() {
    }

    /**
     * Kind of a value that is not null.
     */
    static Kind kindOf(Object value) {
        if (value instanceof Number) {
            return Kind.NUMBER;
        }
        if (value instanceof String) {
            return Kind.TEXT;
        }
        if (value instanceof Boolean) {
            return Kind.BOOLEAN;
        }
        return value instanceof LocalDate || value instanceof LocalDateTime ? Kind.DATE : Kind.OTHER;
    }

    /**
     * Kind of all values in a column, OTHER for mixed columns.
     */
    static Kind kindOf(ColumnType type) {
        switch (type) {
            case INTEGER:
            case DECIMAL:
                return Kind.NUMBER;
            case TEXT:
                return Kind.TEXT;
            case BOOLEAN:
                return Kind.BOOLEAN;
            case DATE:
            case DATE_TIME:
                return Kind.DATE;
            default:
                return Kind.OTHER;
        }
    }

    /**
     * Checks for null and NaN, which can't be compared with anything.
     */
    static boolean isMissing(Object value) {
        return value == null || (value instanceof Double number && number.isNaN())
                || (value instanceof Float decimal && decimal.isNaN());
    }

    /**
     * Compares two values of the same kind, except OTHER.
     */
    static int compare(Object a, Object b) {
        switch (kindOf(a)) {
            case NUMBER:
                return compareNumbers((Number) a, (Number) b);
            case TEXT:
                return ((String) a).compareTo((String) b);
            case BOOLEAN:
                return ((Boolean) a).compareTo((Boolean) b);
            default:
                return toDateTime(a).compareTo(toDateTime(b));
        }
    }

    /**
     * Compares the exact values, also when a double can't hold a large whole number.
     */
    private static int compareNumbers(Number a, Number b) {
        if (a instanceof Long && b instanceof Long) {
            return Long.compare(a.longValue(), b.longValue());
        }
        if (isExactAsDouble(a) && isExactAsDouble(b)) {
            double first = a.doubleValue();
            double second = b.doubleValue();
            // unlike Double.compare, -0.0 is equal to 0.0
            return first < second ? -1 : (first > second ? 1 : 0);
        }
        return toBigDecimal(a).compareTo(toBigDecimal(b));
    }

    /**
     * Checks if a number keeps its exact value as a double.
     */
    private static boolean isExactAsDouble(Number value) {
        if (value instanceof BigDecimal || value instanceof BigInteger) {
            return false;
        }
        return !(value instanceof Long number) || ColumnData.isExactAsDouble(number);
    }

    /**
     * Exact value of a number. Infinity is replaced by a number larger than any double.
     * <br>
     * BigDecimal.valueOf, which code analysers suggest, rounds large numbers. Filters
     * would then find 2^62 different from itself, see FilterTest.
     */
    @SuppressWarnings("java:S2111")
    private static BigDecimal toBigDecimal(Number value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof BigInteger integer) {
            return new BigDecimal(integer);
        }
        if (value instanceof Double || value instanceof Float) {
            double number = value.doubleValue();
            if (Double.isInfinite(number)) {
                return BigDecimal.valueOf(Math.signum(number)).scaleByPowerOfTen(400);
            }
            return new BigDecimal(number); // skipcq: JAVA-W0008
        }
        return new BigDecimal(value.toString());
    }

    /**
     * Converts a value so that equal values are also equal as map keys: 1 and 1.0, or a
     * date and the start of that day.
     */
    static Object toKey(Object value) {
        if (value instanceof Integer || value instanceof Short || value instanceof Byte) {
            return ((Number) value).longValue();
        }
        if (value instanceof Double || value instanceof Float) {
            double number = ((Number) value).doubleValue();
            boolean isWhole = number == Math.rint(number) && Math.abs(number) <= ColumnData.MAX_EXACT_INTEGER;
            return isWhole ? (Object) (long) number : (Object) number;
        }
        return value instanceof LocalDate ? toDateTime(value) : value;
    }

    /**
     * Map key for the values of a row, null and NaN are the same key.
     */
    static Object toRowKey(List<ColumnData> columns, int row) {
        if (columns.size() == 1) {
            Object value = columns.get(0).get(row);
            return isMissing(value) ? null : toKey(value);
        }
        List<Object> key = new ArrayList<>(columns.size());
        for (ColumnData column : columns) {
            Object value = column.get(row);
            key.add(isMissing(value) ? null : toKey(value));
        }
        return key;
    }

    /**
     * A date counts as the start of that day.
     */
    static LocalDateTime toDateTime(Object value) {
        return value instanceof LocalDate date ? date.atStartOfDay() : (LocalDateTime) value;
    }

    /**
     * Checks that a value can be used with a column, and gives all numbers and dates
     * of the same kind the same class.
     *
     * @param name  column name, used in the error message
     * @param type  column type
     * @param value the value, not null
     * @return the value, with ISO 8601 text converted to a date for date columns
     * @throws IllegalArgumentException if the column can't have such values
     */
    static Object fitToColumn(String name, ColumnType type, Object value) {
        Object result = value;
        if (value instanceof Integer || value instanceof Short || value instanceof Byte) {
            result = ((Number) value).longValue();
        } else if (value instanceof Float || (value instanceof BigDecimal && type == ColumnType.DECIMAL)) {
            result = ((Number) value).doubleValue();
        }
        if (type == ColumnType.MIXED) {
            return result;
        }

        Kind expected = kindOf(type);
        if (expected == Kind.DATE && value instanceof String text) {
            try {
                return text.contains("T") ? (Object) LocalDateTime.parse(text) : LocalDate.parse(text);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("Column '" + name + "' is " + type + ", '" + text
                        + "' is not a date like 2024-01-31 or 2024-01-31T10:15", e);
            }
        }
        if (kindOf(result) != expected) {
            throw new IllegalArgumentException("Column '" + name + "' is " + type + " and can't be used with "
                    + (value instanceof String ? "text '" + value + "'" : value.getClass().getSimpleName() + " " + value));
        }
        return result;
    }
}
