package com.fahmatrix;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Converts columns to another type. Values that can't be converted without losing
 * information are reported, never replaced.
 */
final class ColumnConverter {

    private static final Pattern DECIMAL = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
    private static final int MAX_REPORTED = 5;

    /**
     * Only static methods.
     */
    private ColumnConverter() {
    }

    /**
     * Converts all values of a column
     * <br>
     * 
     * @param name       column name, used in the error message
     * @param data       values to convert
     * @param type       type to convert to
     * @param nullValues texts that stand for a missing value
     * @return the converted column
     * @throws IllegalArgumentException if some values can't be converted
     */
    static ColumnData convert(String name, ColumnData data, ColumnType type, Set<String> nullValues) {
        if (data.type() == type && nullValues.isEmpty()) {
            return data;
        }

        List<Object> converted = new ArrayList<>(data.size());
        StringBuilder failures = new StringBuilder();
        int failureCount = 0;
        for (int i = 0; i < data.size(); i++) {
            Object value = data.get(i);
            if (value instanceof String text && nullValues.contains(text.trim())) {
                value = null;
            }
            Object result = value == null ? null : convertValue(value, type);
            if (result == null && value != null && !isBlankText(value)) {
                failureCount++;
                if (failureCount <= MAX_REPORTED) {
                    failures.append(failureCount == 1 ? "" : ", ").append("'").append(value)
                            .append("' (row ").append(i).append(")");
                }
            }
            converted.add(result);
        }
        if (failureCount > 0) {
            throw new IllegalArgumentException("Column '" + name + "' has " + failureCount
                    + " values that can't be converted to " + type + ": " + failures
                    + (failureCount > MAX_REPORTED ? ", ..." : ""));
        }
        return ColumnData.of(converted, type);
    }

    /**
     * Checks for text without any content, which converts to null.
     */
    private static boolean isBlankText(Object value) {
        return value instanceof String text && text.isBlank();
    }

    /**
     * Converts one value, or returns null if it does not fit the type.
     */
    private static Object convertValue(Object value, ColumnType type) {
        switch (type) {
            case INTEGER:
                return toInteger(value);
            case DECIMAL:
                return toDecimal(value);
            case BOOLEAN:
                return toBoolean(value);
            case DATE:
                return toDate(value);
            case DATE_TIME:
                return toDateTime(value);
            case TEXT:
                return value.toString();
            default:
                return value;
        }
    }

    /**
     * Converts text and numbers without a fraction.
     */
    private static Object toInteger(Object value) {
        if (value instanceof Long) {
            return value;
        }
        if (value instanceof Double number) {
            boolean exact = number == Math.rint(number) && Math.abs(number) <= ColumnData.MAX_EXACT_INTEGER;
            return exact ? (Object) number.longValue() : null;
        }
        if (value instanceof String || value instanceof Number) {
            try {
                return Long.parseLong(value.toString().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * Converts text and numbers.
     */
    private static Object toDecimal(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String text && DECIMAL.matcher(text.trim()).matches()) {
            return Double.parseDouble(text.trim());
        }
        return null;
    }

    /**
     * Converts the texts "true" and "false" in any letter case.
     */
    private static Object toBoolean(Object value) {
        if (value instanceof Boolean) {
            return value;
        }
        String text = value.toString().trim();
        if ("true".equalsIgnoreCase(text)) {
            return Boolean.TRUE;
        }
        return "false".equalsIgnoreCase(text) ? Boolean.FALSE : null;
    }

    /**
     * Converts ISO 8601 text such as "2024-01-31", and midnight of a day.
     */
    private static Object toDate(Object value) {
        if (value instanceof LocalDate) {
            return value;
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.toLocalTime().equals(LocalTime.MIDNIGHT) ? dateTime.toLocalDate() : null;
        }
        if (value instanceof String text) {
            try {
                return LocalDate.parse(text.trim());
            } catch (DateTimeParseException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * Converts ISO 8601 text such as "2024-01-31T10:15", and dates.
     */
    private static Object toDateTime(Object value) {
        if (value instanceof LocalDateTime) {
            return value;
        }
        if (value instanceof String text) {
            try {
                return LocalDateTime.parse(text.trim().replace(' ', 'T'));
            } catch (DateTimeParseException e) {
                // may be a date without a time
            }
        }
        return toDate(value) instanceof LocalDate date ? date.atStartOfDay() : null;
    }
}
