# Changelog

## Unreleased

### Changed (may affect existing code)

- Whole numbers are always `Long`, also when added as `Integer` or read from CSV, XLSX and ODS files. Columns with whole numbers and decimals are all `Double`.
- `head()` and `tail()` keep the original row labels.
- All columns must have one value per row, `addColumn` and the constructor reject other lengths. Before, they failed later.
- XLSX and ODS: cells with a date format are read as `LocalDate` or `LocalDateTime`, and dates are written as real dates.
- `describe()` shows `-` instead of `0.0` for columns without numbers.
- Statistics of a `Series` ignore `NaN`, like they ignore nulls.
- Selecting by a repeated row label returns its first row, like `getByLabel`.
- Reading and writing files now throws `UncheckedIOException` instead of printing the stack trace and continuing. A failed read keeps the data already in the DataFrame.
- `getColumn` throws `IllegalArgumentException` naming the missing column instead of a `NullPointerException`.
- CSV: columns with leading zeros stay text and values such as `+5` or `1.5f` stay text.
- CSV: rows with more values than the header are rejected with their line number, instead of dropping the extra values. Blank lines are skipped.
- CSV: `null` is written as an empty cell instead of the text `null`.
- CSV and JSON files are always read and written as UTF-8.
- JSON: malformed files are rejected. Nested values are kept as JSON text.
- XLSX: text cells that look like numbers stay text, and boolean cells are read as `Boolean`.

### Fixed

- CSV: quotes were only recognised when the header was quoted.
- CSV: values with line breaks, empty last cells, pipe delimiters, repeated column names and byte order marks.
- JSON: missing keys moved later values to the wrong row. Escapes and structural characters inside strings were misread.
- XLSX: blank cells moved later values to the wrong column, and the row index had the wrong length.
- ODS: repeated rows, merged cells, comments, repeated spaces and multi-line cells.
- Column order was lost by filters, row and column selection, and XLSX and ODS export.
- `select()` ignored part of the selection when positions and labels were mixed, and returned no columns when only row labels were given.
- `getColumnsByPosition` returned the wrong number of rows.
- Filters without matches returned a DataFrame that failed on further use.
- ODS export produced an invalid `styles.xml`. JSON export wrote `NaN`, which is not valid JSON.

### Added

- `DataFrame.groupBy()` with `count`, `countDistinct`, `sum`, `mean`, `median`, `min`, `max` and `stdDev`, and `DataFrame.agg()` for all rows.
- `DataFrame.join()`, inner and left, and `DataFrame.renameColumn()`.
- `DataFrame.filter()` with conditions on numbers, text, booleans and dates, combined with `and`, `or` and `not`.
- `DataFrame.sortBy()` for one or more columns, `dropNulls()` and `fillNulls()`.
- Column types: `DataFrame.schema()`, `DataFrame.asType()`, `Series.type()` and `Series.nullCount()`. Numbers are stored in primitive arrays.
- `DataFrame.getColumnNames()` and `Series.size()`.
- Unit tests and continuous integration on Java 17 and 21.
