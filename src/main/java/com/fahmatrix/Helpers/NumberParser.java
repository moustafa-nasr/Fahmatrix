package com.fahmatrix.Helpers;

import java.util.regex.Pattern;

/**
 * Converts text to numbers, only when the number keeps all its characters.
 */
public final class NumberParser {

    private static final Pattern INTEGER = Pattern.compile("0|-?[1-9][0-9]{0,18}");
    private static final Pattern DECIMAL = Pattern
            .compile("-?(?:(?:0|[1-9][0-9]*)\\.[0-9]*|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");

    /**
     * Only static methods.
     */
    private NumberParser() {
    }

    /**
     * Parse a value that may be a number
     * <br>
     * 
     * @param value text without spaces around it
     * @return Long, Double, or the same text if it is not a plain number. Values like
     *         "00123", "+5" and "1e5" are not
     */
    public static Object parse(String value) {
        if (value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        if (first != '-' && first != '.' && (first < '0' || first > '9')) {
            return value;
        }
        if (INTEGER.matcher(value).matches()) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                return value; // larger than a long
            }
        }
        return DECIMAL.matcher(value).matches() ? (Object) Double.parseDouble(value) : value;
    }
}
