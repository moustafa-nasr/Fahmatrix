package com.fahmatrix.Importers;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.fahmatrix.Helpers.TableBuilder;

/**
 * Reads delimited text files (CSV, TSV ...) as described in
 * <a href="https://datatracker.ietf.org/doc/html/rfc4180">RFC 4180</a>.
 * <br>
 * Files must be UTF-8. The delimiter is detected from the header.
 * Quoted values may contain delimiters, line breaks and doubled quotes.
 */
public class CsvImporter {

    private static final char[] DELIMITERS = { ',', '\t', ';', '|', '#', ':' };
    private static final int MAX_HEADER_LENGTH = 1 << 20;

    // Only text that a number can represent without losing characters is converted
    private static final Pattern INTEGER = Pattern.compile("0|-?[1-9][0-9]{0,18}");
    private static final Pattern DECIMAL = Pattern
            .compile("-?(?:(?:0|[1-9][0-9]*)\\.[0-9]*|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
    private static final Pattern LEADING_ZERO = Pattern.compile("0[0-9]+");

    private Map<String, List<Object>> columns = new LinkedHashMap<>();
    private List<String> index = new ArrayList<>();

    // Parser state
    private BufferedReader reader;
    private char delimiter;
    private int next;
    private long line;
    private long recordEndLine;
    private final StringBuilder field = new StringBuilder();

    /**
     * Reads a CSV file, the first record holds the column names
     * <br>
     * 
     * @param filePath the path to the CSV file
     * @throws IOException if the file can't be read, is not UTF-8 or is malformed
     */
    public void readCSV(String filePath) throws IOException {
        try (BufferedReader input = Files.newBufferedReader(Paths.get(filePath), StandardCharsets.UTF_8)) {
            reader = input;
            line = 1;

            input.mark(1);
            if (input.read() != '\uFEFF') { // byte order mark
                input.reset();
            }
            delimiter = detectDelimiter();
            next = input.read();

            List<Object> header = readRecord(false);
            if (header.isEmpty()) {
                columns = new LinkedHashMap<>();
                index = new ArrayList<>();
                return;
            }

            List<String> names = new ArrayList<>();
            for (Object name : header) {
                names.add((String) name);
            }
            TableBuilder table = new TableBuilder(names);
            boolean[] hasLeadingZeros = new boolean[names.size()];

            while (true) {
                List<Object> row = readRecord(true);
                if (row.isEmpty())
                    break;
                if (row.size() > names.size()) {
                    row = TableBuilder.trimTrailingNulls(row);
                    if (row.size() > names.size()) {
                        throw new IOException("Expected " + names.size() + " values but found " + row.size()
                                + " in the record ending at line " + recordEndLine);
                    }
                }
                for (int i = 0; i < row.size(); i++) {
                    if (!hasLeadingZeros[i] && row.get(i) instanceof String text) {
                        hasLeadingZeros[i] = LEADING_ZERO.matcher(text).matches();
                    }
                }
                table.addRow(row);
            }

            columns = table.getColumns();
            index = table.getIndex();
            keepCodesAsText(hasLeadingZeros);
        } finally {
            reader = null;
        }
    }

    /**
     * A column with values like "00123" holds codes, not quantities. Keep all of it
     * as text rather than mixing strings and integers.
     */
    private void keepCodesAsText(boolean[] hasLeadingZeros) {
        int position = 0;
        for (List<Object> values : columns.values()) {
            if (hasLeadingZeros[position++]) {
                values.replaceAll(v -> v instanceof Integer || v instanceof Long ? v.toString() : v);
            }
        }
    }

    /**
     * Finds the most common delimiter of the header, ignoring quoted text
     */
    private char detectDelimiter() throws IOException {
        int[] counts = new int[DELIMITERS.length];
        boolean inQuotes = false;

        reader.mark(MAX_HEADER_LENGTH);
        for (int i = 0; i < MAX_HEADER_LENGTH; i++) {
            int c = reader.read();
            if (c == -1 || (!inQuotes && (c == '\n' || c == '\r')))
                break;
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                for (int d = 0; d < DELIMITERS.length; d++) {
                    if (c == DELIMITERS[d])
                        counts[d]++;
                }
            }
        }
        reader.reset();

        int best = 0;
        for (int d = 1; d < counts.length; d++) {
            if (counts[d] > counts[best])
                best = d;
        }
        return DELIMITERS[best];
    }

    /**
     * Reads the next record that is not a blank line
     * 
     * @param parseValues convert the values to numbers when possible
     * @return the values, or an empty list at the end of the file
     */
    private List<Object> readRecord(boolean parseValues) throws IOException {
        while (next == '\n' || next == '\r') {
            skipLineBreak();
        }
        List<Object> values = new ArrayList<>();
        if (next == -1)
            return values;

        while (true) {
            String text = readField();
            values.add(parseValues ? parseValue(text) : text);
            if (next != delimiter)
                break;
            next = reader.read();
        }
        recordEndLine = line;
        if (next != -1) {
            skipLineBreak();
        }
        return values;
    }

    /**
     * Reads one value and stops at the delimiter, line break or end of file after it
     */
    private String readField() throws IOException {
        field.setLength(0);
        while ((next == ' ' || next == '\t') && next != delimiter) {
            next = reader.read();
        }

        boolean quoted = next == '"';
        int quotedLength = 0;
        if (quoted) {
            readQuotedText();
            quotedLength = field.length();
        }
        while (next != -1 && next != delimiter && next != '\n' && next != '\r') {
            field.append((char) next);
            next = reader.read();
        }

        // Spaces inside the quotes belong to the value, the ones outside do not
        int end = field.length();
        while (end > quotedLength && Character.isWhitespace(field.charAt(end - 1))) {
            end--;
        }
        return field.substring(0, end);
    }

    /**
     * Appends the text between two quotes to the current field. Starts at the opening
     * quote and stops after the closing one.
     */
    private void readQuotedText() throws IOException {
        long startLine = line;
        while (true) {
            next = reader.read();
            if (next == -1) {
                throw new IOException("Quoted value starting at line " + startLine + " is never closed");
            }
            if (next == '"') {
                next = reader.read();
                if (next != '"')
                    return;
            } else if (next == '\n') {
                line++;
            }
            field.append((char) next);
        }
    }

    /**
     * Moves past one line break, either \n, \r or \r\n.
     */
    private void skipLineBreak() throws IOException {
        int first = next;
        next = reader.read();
        if (first == '\r' && next == '\n') {
            next = reader.read();
        }
        line++;
    }

    /**
     * Parses a string value into an appropriate data type (Double, Integer, Long or
     * String). Blank values become null.
     */
    private static Object parseValue(String value) {
        if (value.isEmpty())
            return null;

        char first = value.charAt(0);
        if (first != '-' && first != '.' && (first < '0' || first > '9'))
            return value;

        if (INTEGER.matcher(value).matches()) {
            try {
                long number = Long.parseLong(value);
                if (number == (int) number)
                    return (int) number;
                return number;
            } catch (NumberFormatException e) {
                return value; // larger than a long
            }
        }
        return DECIMAL.matcher(value).matches() ? (Object) Double.parseDouble(value) : value;
    }

    /**
     * Returns a map of column names to their corresponding values.
     *
     * @return map of columns
     */
    public Map<String, List<Object>> getColumns() {
        return columns;
    }

    /**
     * Returns the list of row labels.
     *
     * @return list of row labels
     */
    public List<String> getIndex() {
        return index;
    }
}
