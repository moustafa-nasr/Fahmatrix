# Changelog

## Unreleased

### Changed (may affect existing code)

- Reading and writing files now throws `UncheckedIOException` instead of printing the stack trace and continuing. A failed read keeps the data already in the DataFrame.
- `getColumn` throws `IllegalArgumentException` naming the missing column instead of a `NullPointerException`.
- CSV: columns with leading zeros stay text, integers too large for `Integer` become `Long`, and values such as `+5` or `1.5f` stay text.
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

- `DataFrame.getColumnNames()` and `Series.size()`.
- Unit tests and continuous integration on Java 17 and 21.
