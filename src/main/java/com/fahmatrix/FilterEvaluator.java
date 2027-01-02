package com.fahmatrix;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Finds the rows that match a filter.
 * <br>
 * Every filter sorts the rows into "yes" and "no". Rows with missing values are in
 * neither, so negating a filter does not select them.
 */
final class FilterEvaluator {

    private final Function<String, ColumnData> columns;
    private final int rowCount;

    /**
     * Evaluator for the columns of a DataFrame
     * <br>
     * 
     * @param columns  finds a column by name, or throws if it does not exist
     * @param rowCount number of rows
     */
    FilterEvaluator(Function<String, ColumnData> columns, int rowCount) {
        this.columns = columns;
        this.rowCount = rowCount;
    }

    /** Rows that match and rows that don't. */
    private static final class Result {
        private final BitSet yes = new BitSet();
        private final BitSet no = new BitSet();
    }

    /**
     * Positions of the matching rows.
     */
    int[] findRows(Filter filter) {
        return evaluate(filter).yes.stream().toArray();
    }

    /**
     * Evaluates any kind of filter.
     */
    private Result evaluate(Filter filter) {
        if (filter instanceof Filter.Comparison comparison) {
            return compare(comparison);
        }
        if (filter instanceof Filter.And and) {
            return combine(and.filters(), true);
        }
        if (filter instanceof Filter.Or or) {
            return combine(or.filters(), false);
        }
        Result inner = evaluate(((Filter.Not) filter).filter());
        Result result = new Result();
        result.yes.or(inner.no);
        result.no.or(inner.yes);
        return result;
    }

    /**
     * All filters must say yes for "and", while a single no is enough to reject the
     * row. It is the other way around for "or".
     */
    private Result combine(List<Filter> filters, boolean isAnd) {
        Result result = new Result();
        BitSet needsAll = isAnd ? result.yes : result.no;
        BitSet needsOne = isAnd ? result.no : result.yes;
        needsAll.set(0, rowCount);
        for (Filter filter : filters) {
            Result inner = evaluate(filter);
            needsAll.and(isAnd ? inner.yes : inner.no);
            needsOne.or(isAnd ? inner.no : inner.yes);
        }
        return result;
    }

    /**
     * Compares all values of a column.
     */
    private Result compare(Filter.Comparison comparison) {
        ColumnData data = columns.apply(comparison.column());
        Result result = new Result();

        boolean findNulls = comparison.operator() == Filter.Operator.IS_NULL;
        if (findNulls || comparison.operator() == Filter.Operator.NOT_NULL) {
            for (int i = 0; i < rowCount; i++) {
                (Values.isMissing(data.get(i)) == findNulls ? result.yes : result.no).set(i);
            }
            return result;
        }
        if (data.nullCount() == rowCount) {
            return result; // the type of an empty column is not known
        }

        Predicate<Object> test = createTest(comparison, data.type());
        for (int i = 0; i < rowCount; i++) {
            Object value = data.get(i);
            if (!Values.isMissing(value)) {
                (test.test(value) ? result.yes : result.no).set(i);
            }
        }
        return result;
    }

    /**
     * Creates the test for a single value.
     */
    private static Predicate<Object> createTest(Filter.Comparison comparison, ColumnType type) {
        Filter.Operator operator = comparison.operator();
        if (operator.isForText()) {
            return createTextTest(comparison, type);
        }

        List<Object> operands = new ArrayList<>();
        for (Object value : comparison.values()) {
            operands.add(Values.fitToColumn(comparison.column(), type, value));
        }
        if (operator == Filter.Operator.IN) {
            return createInTest(operands, type);
        }

        Object operand = operands.get(0);
        if (operator == Filter.Operator.EQ) {
            return value -> isEqual(value, operand);
        }
        if (operator == Filter.Operator.NE) {
            return value -> !isEqual(value, operand);
        }
        if (type == ColumnType.BOOLEAN || Values.kindOf(operand) == Values.Kind.OTHER) {
            throw new IllegalArgumentException(
                    operator + " can't be used with column '" + comparison.column() + "' and " + operand);
        }
        return value -> Values.kindOf(value) == Values.kindOf(operand)
                && matchesOrder(operator, Values.compare(value, operand));
    }

    /**
     * Checks the result of a comparison.
     */
    private static boolean matchesOrder(Filter.Operator operator, int order) {
        switch (operator) {
            case GT:
                return order > 0;
            case GTE:
                return order >= 0;
            case LT:
                return order < 0;
            default:
                return order <= 0;
        }
    }

    /**
     * Values of different kinds are never equal.
     */
    private static boolean isEqual(Object value, Object operand) {
        Values.Kind kind = Values.kindOf(value);
        if (kind != Values.kindOf(operand)) {
            return false;
        }
        return kind == Values.Kind.OTHER ? value.equals(operand) : Values.compare(value, operand) == 0;
    }

    /**
     * Uses a set when equal values also have the same class, for long lists of ids.
     */
    private static Predicate<Object> createInTest(List<Object> operands, ColumnType type) {
        boolean sameClass = type == ColumnType.TEXT
                || (type == ColumnType.INTEGER && operands.stream().allMatch(Long.class::isInstance));
        if (sameClass) {
            Set<Object> set = new HashSet<>(operands);
            return set::contains;
        }
        return value -> operands.stream().anyMatch(operand -> isEqual(value, operand));
    }

    /**
     * Creates the test of a text operator. Other values of mixed columns are compared
     * as text.
     */
    private static Predicate<Object> createTextTest(Filter.Comparison comparison, ColumnType type) {
        if (type != ColumnType.TEXT && type != ColumnType.MIXED) {
            throw new IllegalArgumentException(comparison.operator() + " needs a text column, but '"
                    + comparison.column() + "' is " + type);
        }
        String operand = (String) comparison.values().get(0);
        switch (comparison.operator()) {
            case CONTAINS:
                return value -> value.toString().contains(operand);
            case STARTS_WITH:
                return value -> value.toString().startsWith(operand);
            case ENDS_WITH:
                return value -> value.toString().endsWith(operand);
            default:
                Pattern pattern = Pattern.compile(operand);
                return value -> pattern.matcher(value.toString()).matches();
        }
    }
}
