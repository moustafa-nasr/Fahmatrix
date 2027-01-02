package com.fahmatrix;

/**
 * Type of the values in a column. Any value can also be null.
 */
public enum ColumnType {
    /** Whole numbers, read as Long. */
    INTEGER,
    /** Numbers with a fraction, read as Double. */
    DECIMAL,
    /** True or false, read as Boolean. */
    BOOLEAN,
    /** Dates without a time, read as java.time.LocalDate. */
    DATE,
    /** Dates with a time, read as java.time.LocalDateTime. */
    DATE_TIME,
    /** Text, read as String. Columns without any value also have this type. */
    TEXT,
    /** Values of different types, each one is kept as it is. */
    MIXED;

    /**
     * Checks if columns of this type only hold numbers
     * <br>
     * 
     * @return true for INTEGER and DECIMAL
     */
    public boolean isNumeric() {
        return this == INTEGER || this == DECIMAL;
    }
}
