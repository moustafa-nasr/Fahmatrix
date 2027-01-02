package com.fahmatrix.Importers;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.fahmatrix.Helpers.RowIndex;

/**
 * Reads a JSON array of objects, one object per row.
 * <br>
 * Keys missing from an object become null. Nested objects and arrays are not
 * expanded, they are kept as JSON text.
 */
public class JsonImporter {

    private static final Pattern NUMBER = Pattern.compile("-?(?:0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?");

    private Map<String, List<Object>> columns = new LinkedHashMap<>();
    private List<String> index = new ArrayList<>();

    // Parser state
    private BufferedReader reader;
    private int next;
    private long line;
    private int rowCount;

    /**
     * Reads JSON data from a UTF-8 text file.
     * <br>
     * 
     * @param filePath the path to the JSON file
     * @throws IOException if the file can't be read or is not a JSON array of
     *                     objects
     */
    public void readJSON(String filePath) throws IOException {
        columns = new LinkedHashMap<>();
        index = new ArrayList<>();
        rowCount = 0;

        try (BufferedReader input = Files.newBufferedReader(Paths.get(filePath), StandardCharsets.UTF_8)) {
            reader = input;
            line = 1;
            next = -1;
            advance();
            if (next == '\uFEFF') { // byte order mark
                advance();
            }

            skipWhitespace();
            if (next != '[') {
                throw error("Must be a JSON array of objects");
            }
            advance();
            skipWhitespace();
            if (next == ']') {
                advance();
            } else {
                do {
                    addRow(readObject());
                } while (hasMore(']'));
            }
            skipWhitespace();
            if (next != -1) {
                throw error("Unexpected text after the array");
            }
        } finally {
            reader = null;
        }

        for (List<Object> values : columns.values()) {
            padWithNulls(values, rowCount);
        }
        index = RowIndex.range("row_", rowCount);
    }

    /**
     * Adds a parsed object as a row. Keys seen for the first time add a new column.
     */
    private void addRow(Map<String, Object> row) {
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            List<Object> values = columns.computeIfAbsent(entry.getKey(), k -> new ArrayList<>());
            padWithNulls(values, rowCount);
            values.add(entry.getValue());
        }
        rowCount++;
    }

    /**
     * Appends nulls until the list has the given size.
     */
    private static void padWithNulls(List<Object> values, int size) {
        while (values.size() < size) {
            values.add(null);
        }
    }

    /**
     * Reads an object that represents one row.
     */
    private Map<String, Object> readObject() throws IOException {
        Map<String, Object> row = new LinkedHashMap<>();
        skipWhitespace();
        expect('{');
        skipWhitespace();
        if (next == '}') {
            advance();
            return row;
        }
        do {
            skipWhitespace();
            String key = readString();
            skipWhitespace();
            expect(':');
            skipWhitespace();
            row.put(key, readValue());
        } while (hasMore('}'));
        return row;
    }

    /**
     * Consumes a comma (true) or the closing character (false)
     */
    private boolean hasMore(char close) throws IOException {
        skipWhitespace();
        if (next == ',') {
            advance();
            return true;
        }
        expect(close);
        return false;
    }

    /**
     * Reads the value of a key.
     */
    private Object readValue() throws IOException {
        if (next == '"')
            return readString();
        if (next == '{' || next == '[')
            return readNestedAsText();

        StringBuilder sb = new StringBuilder();
        while (next != -1 && next != ',' && next != '}' && next != ']' && !isWhitespace(next)) {
            sb.append((char) next);
            advance();
        }
        String text = sb.toString();
        switch (text) {
            case "null":
                return null;
            case "true":
                return true;
            case "false":
                return false;
            default:
                return parseNumber(text);
        }
    }

    /**
     * Converts a number to Long, or to Double if it has a fraction or an exponent.
     */
    private Object parseNumber(String text) throws IOException {
        var matcher = NUMBER.matcher(text);
        if (!matcher.matches()) {
            throw error("Invalid value '" + text + "'");
        }
        if (matcher.group(1) != null || matcher.group(2) != null)
            return Double.parseDouble(text);
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return text; // larger than a long, keep all the digits
        }
    }

    /**
     * Reads a quoted string and decodes its escape sequences.
     */
    private String readString() throws IOException {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (next != '"') {
            if (next == -1) {
                throw error("String is never closed");
            }
            if (next == '\\') {
                advance();
                sb.append(readEscape());
            } else {
                sb.append((char) next);
                advance();
            }
        }
        advance();
        return sb.toString();
    }

    /**
     * Decodes the escape sequence after a backslash.
     */
    private char readEscape() throws IOException {
        int c = next;
        advance();
        switch (c) {
            case '"':
            case '\\':
            case '/':
                return (char) c;
            case 'b':
                return '\b';
            case 'f':
                return '\f';
            case 'n':
                return '\n';
            case 'r':
                return '\r';
            case 't':
                return '\t';
            case 'u':
                int code = 0;
                for (int i = 0; i < 4; i++) {
                    int digit = next == -1 ? -1 : Character.digit((char) next, 16);
                    if (digit == -1) {
                        throw error("Invalid unicode escape");
                    }
                    code = code * 16 + digit;
                    advance();
                }
                return (char) code;
            default:
                throw error("Invalid escape sequence");
        }
    }

    /**
     * Copies a nested object or array without interpreting it. Not recursive, so deep
     * nesting can't overflow the stack.
     */
    private String readNestedAsText() throws IOException {
        StringBuilder sb = new StringBuilder();
        Deque<Integer> closers = new ArrayDeque<>();
        boolean inString = false;
        do {
            if (next == -1) {
                throw error("Nested value is never closed");
            }
            int c = next;
            sb.append((char) c);
            advance();

            if (inString) {
                if (c == '\\' && next != -1) {
                    sb.append((char) next);
                    advance();
                } else if (c == '"') {
                    inString = false;
                }
            } else if (c == '"') {
                inString = true;
            } else if (c == '{') {
                closers.push((int) '}');
            } else if (c == '[') {
                closers.push((int) ']');
            } else if ((c == '}' || c == ']') && closers.pop() != c) {
                throw error("Mismatched brackets");
            }
        } while (!closers.isEmpty());
        return sb.toString();
    }

    /**
     * Moves to the next character and keeps track of the line number.
     */
    private void advance() throws IOException {
        if (next == '\n') {
            line++;
        }
        next = reader.read();
    }

    /**
     * Moves past the given character, or fails if the next one is different.
     */
    private void expect(char c) throws IOException {
        if (next != c) {
            throw error("Expected '" + c + "' but found "
                    + (next == -1 ? "the end of the file" : "'" + (char) next + "'"));
        }
        advance();
    }

    /**
     * Moves to the next character that is not whitespace.
     */
    private void skipWhitespace() throws IOException {
        while (isWhitespace(next)) {
            advance();
        }
    }

    /**
     * Checks for the four whitespace characters allowed by JSON.
     */
    private static boolean isWhitespace(int c) {
        return c == ' ' || c == '\n' || c == '\r' || c == '\t';
    }

    /**
     * Creates an exception that includes the current line number.
     */
    private IOException error(String message) {
        return new IOException("Invalid JSON at line " + line + ": " + message);
    }

    /**
     * Returns the columns map containing all the data.
     * <br>
     * 
     * @return the columns map
     */
    public Map<String, List<Object>> getColumns() {
        return columns;
    }

    /**
     * Returns the index list containing all the row IDs.
     * <br>
     * 
     * @return the index list
     */
    public List<String> getIndex() {
        return index;
    }
}
