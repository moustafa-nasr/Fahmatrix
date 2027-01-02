package com.fahmatrix;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Condition that selects rows, used with {@link DataFrame#filter(Filter)}.
 * <br>
 * Example: {@code df.filter(col("age").gt(30).and(col("city").eq("Cairo")))}
 * <br>
 * Filters are plain data: they can be inspected and compared, and are checked
 * against the columns before they run.
 * <br>
 * Missing values (null and NaN) match no comparison, not even {@code ne} or a
 * negated one. Use {@code isNull()} to select them.
 */
public sealed interface Filter {

    /**
     * Start a condition on a column
     * <br>
     * 
     * @param name column name
     * @return the column, call one of its methods to get a filter
     */
    static Column col(String name) {
        return new Column(name);
    }

    /**
     * Select rows that match both filters
     * <br>
     * 
     * @param other second filter
     * @return combined filter
     */
    default Filter and(Filter other) {
        return new And(append(this instanceof And and ? and.filters() : List.of(this), other));
    }

    /**
     * Select rows that match at least one of the filters
     * <br>
     * 
     * @param other second filter
     * @return combined filter
     */
    default Filter or(Filter other) {
        return new Or(append(this instanceof Or or ? or.filters() : List.of(this), other));
    }

    /**
     * Select rows that don't match this filter
     * <br>
     * 
     * @return negated filter
     */
    default Filter not() {
        return new Not(this);
    }

    /**
     * Copies a list with one more filter.
     */
    private static List<Filter> append(List<Filter> filters, Filter other) {
        List<Filter> result = new ArrayList<>(filters);
        result.add(other);
        return result;
    }

    /** What a comparison checks. */
    enum Operator {
        /** Equal to the value. */
        EQ("="),
        /** Different from the value. */
        NE("!="),
        /** Greater than the value. */
        GT(">"),
        /** Greater than or equal to the value. */
        GTE(">="),
        /** Less than the value. */
        LT("<"),
        /** Less than or equal to the value. */
        LTE("<="),
        /** Equal to any of the values. */
        IN("in"),
        /** Text has the value somewhere in it. */
        CONTAINS("contains"),
        /** Text starts with the value. */
        STARTS_WITH("starts with"),
        /** Text ends with the value. */
        ENDS_WITH("ends with"),
        /** The whole text matches the regular expression. */
        MATCHES("matches"),
        /** The value is missing. */
        IS_NULL("is null"),
        /** The value is not missing. */
        NOT_NULL("is not null");

        private final String symbol;

        /**
         * Operator with its text form.
         */
        Operator(String symbol) {
            this.symbol = symbol;
        }

        /**
         * Checks if the operator only works on text.
         */
        boolean isForText() {
            return this == CONTAINS || this == STARTS_WITH || this == ENDS_WITH || this == MATCHES;
        }

        /**
         * Checks if the number of values is right for the operator.
         */
        boolean accepts(int valueCount) {
            switch (this) {
                case IN:
                    return true;
                case IS_NULL:
                case NOT_NULL:
                    return valueCount == 0;
                default:
                    return valueCount == 1;
            }
        }
    }

    /**
     * Compares the values of a column.
     *
     * @param column   column name
     * @param operator what to check
     * @param values   values to compare with
     */
    record Comparison(String column, Operator operator, List<Object> values) implements Filter {

        /**
         * Checks that the operator can be used with the values.
         */
        public Comparison {
            if (values.stream().anyMatch(Values::isMissing)) {
                throw new IllegalArgumentException(
                        "Can't compare column '" + column + "' with a missing value, use isNull() or notNull()");
            }
            values = List.copyOf(values);
            if (!operator.accepts(values.size())) {
                throw new IllegalArgumentException(operator + " can't be used with " + values.size() + " values");
            }
            if (operator.isForText() && !(values.get(0) instanceof String)) {
                throw new IllegalArgumentException(operator + " needs text, not " + values.get(0));
            }
            if (operator == Operator.MATCHES) {
                Pattern.compile((String) values.get(0)); // fails now instead of when it runs
            }
        }

        /**
         * Readable form
         * <br>
         * 
         * @return ex: age > 30
         */
        @Override
        public String toString() {
            String text = values.stream()
                    .map(v -> v instanceof Number || v instanceof Boolean ? v.toString() : "'" + v + "'")
                    .collect(Collectors.joining(", "));
            if (operator == Operator.IN) {
                text = "(" + text + ")";
            }
            return (column + " " + operator.symbol + " " + text).trim();
        }
    }

    /**
     * Matches when all filters match.
     *
     * @param filters filters to combine
     */
    record And(List<Filter> filters) implements Filter {

        /**
         * Creates the filter with an unmodifiable copy of the list.
         */
        public And {
            filters = List.copyOf(filters);
        }

        /**
         * Readable form
         * <br>
         * 
         * @return ex: (age > 30 and city = 'Cairo')
         */
        @Override
        public String toString() {
            return filters.stream().map(Filter::toString).collect(Collectors.joining(" and ", "(", ")"));
        }
    }

    /**
     * Matches when at least one filter matches.
     *
     * @param filters filters to combine
     */
    record Or(List<Filter> filters) implements Filter {

        /**
         * Creates the filter with an unmodifiable copy of the list.
         */
        public Or {
            filters = List.copyOf(filters);
        }

        /**
         * Readable form
         * <br>
         * 
         * @return ex: (age > 30 or city = 'Cairo')
         */
        @Override
        public String toString() {
            return filters.stream().map(Filter::toString).collect(Collectors.joining(" or ", "(", ")"));
        }
    }

    /**
     * Matches when the filter does not.
     *
     * @param filter filter to negate
     */
    record Not(Filter filter) implements Filter {

        /**
         * Readable form
         * <br>
         * 
         * @return ex: not (age > 30)
         */
        @Override
        public String toString() {
            String text = filter.toString();
            return "not " + (text.startsWith("(") ? text : "(" + text + ")");
        }
    }

    /**
     * Creates conditions on one column.
     *
     * @param name column name
     */
    record Column(String name) {

        /**
         * Creates a comparison with one value.
         */
        private Filter compare(Operator operator, Object value) {
            return new Comparison(name, operator, Collections.singletonList(value));
        }

        /**
         * Equal to a value
         * <br>
         * 
         * @param value number, text, boolean or date. Dates can also be ISO 8601 text
         * @return the filter
         */
        public Filter eq(Object value) {
            return compare(Operator.EQ, value);
        }

        /**
         * Different from a value
         * <br>
         * 
         * @param value value to compare with
         * @return the filter
         */
        public Filter ne(Object value) {
            return compare(Operator.NE, value);
        }

        /**
         * Greater than a value
         * <br>
         * 
         * @param value value to compare with
         * @return the filter
         */
        public Filter gt(Object value) {
            return compare(Operator.GT, value);
        }

        /**
         * Greater than or equal to a value
         * <br>
         * 
         * @param value value to compare with
         * @return the filter
         */
        public Filter gte(Object value) {
            return compare(Operator.GTE, value);
        }

        /**
         * Less than a value
         * <br>
         * 
         * @param value value to compare with
         * @return the filter
         */
        public Filter lt(Object value) {
            return compare(Operator.LT, value);
        }

        /**
         * Less than or equal to a value
         * <br>
         * 
         * @param value value to compare with
         * @return the filter
         */
        public Filter lte(Object value) {
            return compare(Operator.LTE, value);
        }

        /**
         * Between two values, including both of them
         * <br>
         * 
         * @param low  smallest value
         * @param high largest value
         * @return the filter
         */
        public Filter between(Object low, Object high) {
            return gte(low).and(lte(high));
        }

        /**
         * Equal to any of the values
         * <br>
         * 
         * @param values values to compare with
         * @return the filter
         */
        public Filter in(Object... values) {
            return in(Arrays.asList(values));
        }

        /**
         * Equal to any of the values
         * <br>
         * 
         * @param values values to compare with
         * @return the filter
         */
        public Filter in(Collection<?> values) {
            return new Comparison(name, Operator.IN, new ArrayList<>(values));
        }

        /**
         * Text that has the value somewhere in it
         * <br>
         * 
         * @param text text to look for, case sensitive
         * @return the filter
         */
        public Filter contains(String text) {
            return compare(Operator.CONTAINS, text);
        }

        /**
         * Text that starts with the value
         * <br>
         * 
         * @param prefix text to look for, case sensitive
         * @return the filter
         */
        public Filter startsWith(String prefix) {
            return compare(Operator.STARTS_WITH, prefix);
        }

        /**
         * Text that ends with the value
         * <br>
         * 
         * @param suffix text to look for, case sensitive
         * @return the filter
         */
        public Filter endsWith(String suffix) {
            return compare(Operator.ENDS_WITH, suffix);
        }

        /**
         * Text that matches a regular expression as a whole
         * <br>
         * 
         * @param regex regular expression
         * @return the filter
         */
        public Filter matches(String regex) {
            return compare(Operator.MATCHES, regex);
        }

        /**
         * Missing values
         * <br>
         * 
         * @return the filter
         */
        public Filter isNull() {
            return new Comparison(name, Operator.IS_NULL, List.of());
        }

        /**
         * Values that are not missing
         * <br>
         * 
         * @return the filter
         */
        public Filter notNull() {
            return new Comparison(name, Operator.NOT_NULL, List.of());
        }
    }
}
