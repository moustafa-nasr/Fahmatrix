package com.fahmatrix;

import java.util.List;

/**
 * Describes the columns of a DataFrame.
 *
 * @param rowCount number of rows
 * @param columns  columns in order
 */
public record Schema(int rowCount, List<Column> columns) {

    /**
     * Describes one column.
     *
     * @param name      column name
     * @param type      type of its values
     * @param nullCount number of missing values
     */
    public record Column(String name, ColumnType type, int nullCount) {
    }

    /**
     * Creates a schema with an unmodifiable copy of the columns.
     */
    public Schema {
        columns = List.copyOf(columns);
    }

    /**
     * Finds a column by name
     * <br>
     * 
     * @param name column name
     * @return the column description
     * @throws IllegalArgumentException if there is no such column
     */
    public Column column(String name) {
        for (Column column : columns) {
            if (column.name().equals(name)) {
                return column;
            }
        }
        throw new IllegalArgumentException("Column '" + name + "' does not exist");
    }

    /**
     * Lists the columns, one per line
     * <br>
     * 
     * @return ex: "3 rows", then "age: INTEGER, 1 null"
     */
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder().append(rowCount).append(rowCount == 1 ? " row" : " rows");
        for (Column column : columns) {
            text.append('\n').append(column.name()).append(": ").append(column.type());
            if (column.nullCount() > 0) {
                text.append(", ").append(column.nullCount()).append(column.nullCount() == 1 ? " null" : " nulls");
            }
        }
        return text.toString();
    }
}
