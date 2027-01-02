package com.fahmatrix;

import java.util.Locale;
import java.util.Objects;

/**
 * Calculation that turns the values of a column into one value, used with
 * {@link GroupBy#agg(Aggregation...)}.
 * <br>
 * Missing values (null and NaN) are ignored. The result is null when a group has no
 * other values, except for counts.
 *
 * @param function calculation
 * @param column   column name, empty for the number of rows
 * @param name     name of the result column
 */
public record Aggregation(Function function, String column, String name) {

    /** Available calculations. */
    public enum Function {
        /** Number of rows, or of values when there is a column. */
        COUNT,
        /** Number of different values. */
        COUNT_DISTINCT,
        /** Sum, a whole number for INTEGER columns. */
        SUM,
        /** Average. */
        MEAN,
        /** Middle value. */
        MEDIAN,
        /** Smallest value, also for text and dates. */
        MIN,
        /** Largest value, also for text and dates. */
        MAX,
        /** Population standard deviation, like {@link Series#stdDev()}. */
        STD_DEV;

        /**
         * Checks if the calculation only works on numbers.
         */
        boolean needsNumbers() {
            return this == SUM || this == MEAN || this == MEDIAN || this == STD_DEV;
        }
    }

    /**
     * Checks that a column is given, only COUNT works without one.
     */
    public Aggregation {
        Objects.requireNonNull(function, "function");
        Objects.requireNonNull(name, "name");
        if (Objects.requireNonNull(column, "column").isEmpty() && function != Function.COUNT) {
            throw new IllegalArgumentException(function + " needs a column");
        }
    }

    /**
     * Names the result after the calculation and the column.
     */
    private static Aggregation of(Function function, String column) {
        return new Aggregation(function, column, function.name().toLowerCase(Locale.ROOT) + "_" + column);
    }

    /**
     * Number of rows, in a column named "count"
     * <br>
     * 
     * @return the aggregation
     */
    public static Aggregation count() {
        return new Aggregation(Function.COUNT, "", "count");
    }

    /**
     * Number of values that are not missing
     * <br>
     * 
     * @param column column name
     * @return the aggregation, its result is named "count_" + column
     */
    public static Aggregation count(String column) {
        return of(Function.COUNT, column);
    }

    /**
     * Number of different values
     * <br>
     * 
     * @param column column name
     * @return the aggregation, its result is named "count_distinct_" + column
     */
    public static Aggregation countDistinct(String column) {
        return of(Function.COUNT_DISTINCT, column);
    }

    /**
     * Sum of the values
     * <br>
     * 
     * @param column column name
     * @return the aggregation, its result is named "sum_" + column
     */
    public static Aggregation sum(String column) {
        return of(Function.SUM, column);
    }

    /**
     * Average of the values
     * <br>
     * 
     * @param column column name
     * @return the aggregation, its result is named "mean_" + column
     */
    public static Aggregation mean(String column) {
        return of(Function.MEAN, column);
    }

    /**
     * Middle value
     * <br>
     * 
     * @param column column name
     * @return the aggregation, its result is named "median_" + column
     */
    public static Aggregation median(String column) {
        return of(Function.MEDIAN, column);
    }

    /**
     * Smallest value
     * <br>
     * 
     * @param column column name
     * @return the aggregation, its result is named "min_" + column
     */
    public static Aggregation min(String column) {
        return of(Function.MIN, column);
    }

    /**
     * Largest value
     * <br>
     * 
     * @param column column name
     * @return the aggregation, its result is named "max_" + column
     */
    public static Aggregation max(String column) {
        return of(Function.MAX, column);
    }

    /**
     * Population standard deviation
     * <br>
     * 
     * @param column column name
     * @return the aggregation, its result is named "std_dev_" + column
     */
    public static Aggregation stdDev(String column) {
        return of(Function.STD_DEV, column);
    }

    /**
     * Choose another name for the result
     * <br>
     * 
     * @param newName name of the result column
     * @return the renamed aggregation
     */
    public Aggregation as(String newName) {
        return new Aggregation(function, column, newName);
    }
}
