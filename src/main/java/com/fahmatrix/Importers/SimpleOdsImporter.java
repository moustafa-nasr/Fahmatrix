package com.fahmatrix.Importers;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import com.fahmatrix.Helpers.FileHelpers;
import com.fahmatrix.Helpers.NumberParser;
import com.fahmatrix.Helpers.TableBuilder;

/**
 * Reads the first sheet of an ODS (OpenDocument Spreadsheet) file.
 * <br>
 * The first row holds the column names.
 */
public class SimpleOdsImporter {

    private static final int MAX_ROWS = 1 << 20; // LibreOffice limits
    private static final int MAX_COLUMNS = 16384;

    private Map<String, List<Object>> columns = new LinkedHashMap<>();
    private List<String> index = new ArrayList<>();

    /**
     * Main Read ODS method
     * <br>
     * Reads the first sheet, its first row holds the column names
     * <br>
     * 
     * @param filePath file path as a string
     * @throws IOException                  if the file can't be read or has no sheet
     * @throws ParserConfigurationException if the XML parser can't be configured
     * @throws SAXException                 if the file contains invalid XML
     */
    public void readOds(String filePath) throws IOException, ParserConfigurationException, SAXException {
        TableBuilder table = readFirstSheet(filePath);
        columns = table.getColumns();
        index = table.getIndex();
    }

    /**
     * Get the parsed columns
     * <br>
     * 
     * @return parsed columns
     */
    public Map<String, List<Object>> getColumns() {
        return columns;
    }

    /**
     * Get the parsed index
     * <br>
     * 
     * @return parsed index
     */
    public List<String> getIndex() {
        return index;
    }

    /**
     * Main reading ODS method
     * <br>
     * 
     * @param filePath file path as a string
     * @return the sheet data
     * @throws IOException                  if the file can't be read or has no sheet
     * @throws ParserConfigurationException if the XML parser can't be configured
     * @throws SAXException                 if the file contains invalid XML
     */
    private TableBuilder readFirstSheet(String filePath)
            throws IOException, ParserConfigurationException, SAXException {
        try (ZipFile zip = new ZipFile(filePath)) {
            // Parse content.xml (main spreadsheet data)
            ZipEntry contentEntry = zip.getEntry("content.xml");
            if (contentEntry == null) {
                throw new IOException("content.xml not found in ODS file");
            }

            try (InputStream stream = zip.getInputStream(contentEntry)) {
                // Find the first table (sheet)
                NodeList tableNodes = FileHelpers.parseXml(stream).getElementsByTagName("table:table");
                if (tableNodes.getLength() == 0) {
                    throw new IOException("No tables found in ODS file");
                }
                return readSheet(((Element) tableNodes.item(0)).getElementsByTagName("table:table-row"));
            }
        }
    }

    /**
     * Reads all rows of a sheet, the first one holds the column names.
     */
    private TableBuilder readSheet(NodeList rowNodes) throws IOException {
        TableBuilder table = null;
        long rowCount = 0;

        for (int i = 0; i < rowNodes.getLength(); i++) {
            Element row = (Element) rowNodes.item(i);
            int times = getRepeatCount(row, "table:number-rows-repeated", MAX_ROWS);
            rowCount += times;
            if (rowCount > MAX_ROWS) {
                throw new IOException("Sheet has more than " + MAX_ROWS + " rows");
            }

            List<Object> values = readRow(row, table == null);
            if (table == null) {
                // First row = headers
                List<String> headers = new ArrayList<>();
                for (Object header : TableBuilder.trimTrailingNulls(values)) {
                    headers.add(header == null ? null : header.toString().trim());
                }
                table = new TableBuilder(headers);
                times--;
            }
            if (times > 0) {
                table.addSheetRow(values, times);
            }
        }
        return table == null ? new TableBuilder(List.of()) : table;
    }

    /**
     * Helper method to read a row, equal neighbour cells are stored only once with a
     * repeat count
     */
    private List<Object> readRow(Element row, boolean isHeader) throws IOException {
        List<Object> values = new ArrayList<>();
        for (Element cell : FileHelpers.childElements(row, "table:table-cell", "table:covered-table-cell")) {
            int times = getRepeatCount(cell, "table:number-columns-repeated", MAX_COLUMNS);
            if (values.size() + times > MAX_COLUMNS) {
                throw new IOException("Sheet has more than " + MAX_COLUMNS + " columns");
            }
            Object value = isHeader ? getCellTextContent(cell) : parseCellValue(cell);
            for (int i = 0; i < times; i++) {
                values.add(value);
            }
        }
        return values;
    }

    /**
     * Reads a repeat attribute, 1 if it is missing. Values above the limit are rejected
     * so a damaged file can not exhaust the memory.
     */
    private static int getRepeatCount(Element element, String attribute, int max) throws IOException {
        String value = element.getAttribute(attribute);
        if (value.isEmpty())
            return 1;
        int count = Integer.parseInt(value);
        if (count < 1 || count > max) {
            throw new IOException("Invalid " + attribute + " '" + value + "'");
        }
        return count;
    }

    /**
     * Helper method to get text content from a table cell
     * <br>
     * 
     * @param cell ODS table cell element
     * @return text content as string, or null if it is blank
     */
    private String getCellTextContent(Element cell) {
        StringBuilder text = new StringBuilder();
        boolean first = true;
        for (Element paragraph : FileHelpers.childElements(cell, "text:p")) {
            if (!first) {
                text.append('\n');
            }
            first = false;
            appendText(paragraph, text);
        }
        return text.toString().isBlank() ? null : text.toString();
    }

    /**
     * Repeated spaces, tabs and line breaks are stored as elements
     */
    private static void appendText(Node parent, StringBuilder text) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            switch (node.getNodeName()) {
                case "#text":
                case "#cdata-section":
                    text.append(node.getNodeValue());
                    break;
                case "text:s":
                    String count = ((Element) node).getAttribute("text:c");
                    text.append(" ".repeat(count.isEmpty() ? 1 : Math.min(Integer.parseInt(count), 1 << 16)));
                    break;
                case "text:tab":
                    text.append('\t');
                    break;
                case "text:line-break":
                    text.append('\n');
                    break;
                default:
                    appendText(node, text);
            }
        }
    }

    /**
     * Converts a number to Long or Double
     */
    private static Object parseNumber(String value) {
        Object number = NumberParser.parse(value.trim());
        return number instanceof String ? (Object) Double.parseDouble(value) : number;
    }

    /**
     * Helper method to parse cell value with type detection
     * <br>
     * 
     * @param cell ODS table cell element
     * @return parsed cell value as appropriate type
     */
    private Object parseCellValue(Element cell) {
        String valueType = cell.getAttribute("office:value-type");
        String textContent = getCellTextContent(cell);

        if (textContent == null || textContent.trim().isEmpty()) {
            return null;
        }

        // Handle different value types
        switch (valueType) {
            case "float":
                String floatValue = cell.getAttribute("office:value");
                if (!floatValue.isEmpty()) {
                    try {
                        return parseNumber(floatValue);
                    } catch (NumberFormatException e) {
                        // Fall back to text content
                    }
                }
                try {
                    return parseNumber(textContent);
                } catch (NumberFormatException e) {
                    return textContent;
                }

            case "currency":
                String currencyValue = cell.getAttribute("office:value");
                if (!currencyValue.isEmpty()) {
                    try {
                        return parseNumber(currencyValue);
                    } catch (NumberFormatException e) {
                        // Fall back to text content
                    }
                }
                return textContent;

            case "percentage":
                String percentValue = cell.getAttribute("office:value");
                if (!percentValue.isEmpty()) {
                    try {
                        return Double.parseDouble(percentValue) * 100; // Convert to percentage
                    } catch (NumberFormatException e) {
                        // Fall back to text content
                    }
                }
                return textContent;

            case "date":
                String dateValue = cell.getAttribute("office:date-value");
                if (!dateValue.isEmpty()) {
                    return FileHelpers.parseIsoDate(dateValue);
                }
                return textContent;

            case "time":
                String timeValue = cell.getAttribute("office:time-value");
                if (!timeValue.isEmpty()) {
                    return timeValue; // Return as string for now
                }
                return textContent;

            case "boolean":
                String boolValue = cell.getAttribute("office:boolean-value");
                if (!boolValue.isEmpty()) {
                    return Boolean.parseBoolean(boolValue);
                }
                return textContent;

            case "string":
            default:
                return textContent;
        }
    }
}
