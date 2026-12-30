package com.fahmatrix.Exporters;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A class responsible for exporting data in CSV format.
 * <br>
 * 
 */
public class CsvExporter {

    private String fileName;
    private char delimiter = ',';
    private boolean hasQuotes = true;

    /**
     * Constructs a new CsvExporter instance with the specified file name.
     * <br>
     *
     * @param fileName the file name to export
     */
    public CsvExporter(String fileName) {
        this.fileName = fileName;
    }

    /**
     * Constructs a new CsvExporter instance with the specified file name,
     * delimiter and hasQuotes flags. The delimiter is used to separate fields in
     * the CSV file.
     * <br>
     * 
     * @param fileName  the file name to export
     * @param delimiter the character used as field separator (default: ',')
     * @param hasQuotes whether fields are enclosed with quotes (default: true)
     */
    public CsvExporter(String fileName, char delimiter, boolean hasQuotes) {
        this.fileName = fileName;
        this.delimiter = delimiter;
        this.hasQuotes = hasQuotes;
    }

    /**
     * Returns the file name associated with this CsvExporter instance.
     * <br>
     * 
     * @return the file name
     */
    public String getFileName() {
        return fileName;
    }

    /**
     * Sets the file name for this CsvExporter instance.
     * <br>
     * 
     * @param fileName the new file name
     */
    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    /**
     * Save CSV data to file
     * <br>
     *
     * @param columns Map of column names to values
     * @throws IOException if failed to write to file
     */
    public void saveCSV(Map<String, List<Object>> columns) throws IOException {

        // 1. Create parent directories if they don't exist
        File file = new File(fileName);
        File parentDir = file.getParentFile();

        if (parentDir != null) { // Check if path has parent directories
            parentDir.mkdirs(); // Create all necessary parent directories
        }

        // 2. Create the file if it doesn't exist
        if (!file.exists()) {
            boolean created = file.createNewFile();
            if (!created) {
                throw new IOException("Failed to create file: " + fileName);
            }
        }

        // 3. Write CSV data
        try (BufferedWriter writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
            writeRecord(writer, new ArrayList<>(columns.keySet()));

            int rowCount = columns.values().stream()
                    .mapToInt(List::size)
                    .max()
                    .orElse(0);

            List<Object> row = new ArrayList<>(columns.size());
            for (int i = 0; i < rowCount; i++) {
                row.clear();
                for (List<Object> values : columns.values()) {
                    row.add(i < values.size() ? values.get(i) : null);
                }
                writeRecord(writer, row);
            }
        }
    }

    /**
     * Writes one line. Nulls are written as empty values.
     */
    private void writeRecord(BufferedWriter writer, List<Object> values) throws IOException {
        // A lone null would be a blank line, which readers skip
        if (values.size() == 1 && values.get(0) == null) {
            writer.write("\"\"");
        } else {
            for (int i = 0; i < values.size(); i++) {
                if (i > 0) {
                    writer.write(delimiter);
                }
                if (values.get(i) != null) {
                    writer.write(format(values.get(i).toString()));
                }
            }
        }
        writer.newLine();
    }

    /**
     * Quotes the value if asked to, or if it can't be read back without quotes
     * https://datatracker.ietf.org/doc/html/rfc4180#page-2
     */
    private String format(String value) {
        boolean needsQuotes = hasQuotes || value.isEmpty() || !value.equals(value.strip());
        for (int i = 0; i < value.length() && !needsQuotes; i++) {
            char c = value.charAt(i);
            needsQuotes = c == delimiter || c == '"' || c == '\n' || c == '\r';
        }
        return needsQuotes ? "\"" + value.replace("\"", "\"\"") + "\"" : value;
    }

}
