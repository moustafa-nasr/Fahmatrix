package com.fahmatrix.Importers;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import com.fahmatrix.Helpers.ExcelDates;
import com.fahmatrix.Helpers.FileHelpers;
import com.fahmatrix.Helpers.NumberParser;
import com.fahmatrix.Helpers.TableBuilder;

/**
 * Reads the first sheet of a Microsoft Excel XLSX file.
 * <br>
 * The first row holds the column names.
 */
public class SimpleXlsxImporter {

    private static final int MAX_COLUMNS = 16384; // Excel limit

    private Map<String, List<Object>> columns = new LinkedHashMap<>();
    private List<String> index = new ArrayList<>();

    private final List<ExcelDates.Format> cellFormats = new ArrayList<>(); // by style id
    private boolean date1904;

    /**
     * Main Read Excel method
     * <br>
     * Reads the first sheet, its first row holds the column names
     * <br>
     * 
     * @param filePath file path as a string
     * @throws IOException                  if the file can't be read or has no sheet
     * @throws ParserConfigurationException if the XML parser can't be configured
     * @throws SAXException                 if the file contains invalid XML
     */
    public void readExcel(String filePath) throws IOException, ParserConfigurationException, SAXException {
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
     * Main reading excel method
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
            // Parse shared strings (text values)
            List<String> sharedStrings = new ArrayList<>();
            ZipEntry sharedStringsEntry = zip.getEntry("xl/sharedStrings.xml");
            if (sharedStringsEntry != null) {
                try (InputStream stream = zip.getInputStream(sharedStringsEntry)) {
                    for (Element si : FileHelpers.childElements(
                            FileHelpers.parseXml(stream).getDocumentElement(), "si")) {
                        sharedStrings.add(getRichText(si));
                    }
                }
            }

            readDateFormats(zip);

            // Parse first sheet
            ZipEntry sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml");
            if (sheetEntry == null) {
                throw new IOException("xl/worksheets/sheet1.xml not found in XLSX file");
            }
            try (InputStream stream = zip.getInputStream(sheetEntry)) {
                return readSheet(FileHelpers.parseXml(stream).getDocumentElement(), sharedStrings);
            }
        }
    }

    /**
     * Cells only refer to a style, find the ones that show dates
     */
    private void readDateFormats(ZipFile zip) throws IOException, ParserConfigurationException, SAXException {
        cellFormats.clear();
        ZipEntry stylesEntry = zip.getEntry("xl/styles.xml");
        if (stylesEntry != null) {
            try (InputStream stream = zip.getInputStream(stylesEntry)) {
                Element styles = FileHelpers.parseXml(stream).getDocumentElement();
                Map<Integer, ExcelDates.Format> custom = new HashMap<>();
                for (Element formats : FileHelpers.childElements(styles, "numFmts")) {
                    for (Element format : FileHelpers.childElements(formats, "numFmt")) {
                        custom.put(Integer.valueOf(format.getAttribute("numFmtId")),
                                ExcelDates.customFormat(format.getAttribute("formatCode")));
                    }
                }
                for (Element cellStyles : FileHelpers.childElements(styles, "cellXfs")) {
                    for (Element style : FileHelpers.childElements(cellStyles, "xf")) {
                        String id = style.getAttribute("numFmtId");
                        int formatId = id.isEmpty() ? 0 : Integer.parseInt(id);
                        cellFormats.add(custom.getOrDefault(formatId, ExcelDates.builtInFormat(formatId)));
                    }
                }
            }
        }

        date1904 = false;
        ZipEntry workbookEntry = zip.getEntry("xl/workbook.xml");
        if (workbookEntry != null) {
            try (InputStream stream = zip.getInputStream(workbookEntry)) {
                for (Element properties : FileHelpers.childElements(
                        FileHelpers.parseXml(stream).getDocumentElement(), "workbookPr")) {
                    String value = properties.getAttribute("date1904");
                    date1904 = "1".equals(value) || "true".equals(value);
                }
            }
        }
    }

    /**
     * Converts a cell stored as a number, which can also be a date
     */
    private Object parseNumber(String value, String style) {
        int styleId = style.isEmpty() ? 0 : Integer.parseInt(style);
        ExcelDates.Format format = styleId < cellFormats.size() ? cellFormats.get(styleId) : ExcelDates.Format.NUMBER;
        if (format != ExcelDates.Format.NUMBER) {
            Object date = ExcelDates.fromSerial(Double.parseDouble(value), format, date1904);
            if (!(date instanceof Double)) {
                return date;
            }
        }
        Object number = NumberParser.parse(value);
        return number instanceof String ? (Object) Double.parseDouble(value) : number;
    }

    /**
     * Converts a cell stored as ISO 8601 text
     */
    private static Object parseIsoDate(String value) {
        return value.isEmpty() ? null : FileHelpers.parseIsoDate(value);
    }

    /**
     * Reads all rows of a sheet, the first one holds the column names.
     */
    private TableBuilder readSheet(Element worksheet, List<String> sharedStrings) throws IOException {
        TableBuilder table = null;
        int previousRow = 0;

        for (Element sheetData : FileHelpers.childElements(worksheet, "sheetData")) {
            for (Element row : FileHelpers.childElements(sheetData, "row")) {
                List<Object> values = readRow(row, sharedStrings);
                String reference = row.getAttribute("r");
                int rowNumber = reference.isEmpty() ? previousRow + 1 : Integer.parseInt(reference);

                if (table == null) {
                    // First row = headers
                    List<String> headers = new ArrayList<>();
                    for (Object header : TableBuilder.trimTrailingNulls(values)) {
                        headers.add(header == null ? null : headerText(header));
                    }
                    table = new TableBuilder(headers);
                } else {
                    // Rows without any cell can be left out of the file
                    if (rowNumber - previousRow > 1) {
                        table.addSheetRow(List.of(), rowNumber - previousRow - 1);
                    }
                    table.addSheetRow(values, 1);
                }
                previousRow = rowNumber;
            }
        }
        return table == null ? new TableBuilder(List.of()) : table;
    }

    /**
     * Whole numbers used as a header, such as years, are named "2024" not "2024.0"
     */
    private static String headerText(Object header) {
        if (header instanceof Double number && number == Math.rint(number) && Math.abs(number) < 1e15)
            return String.valueOf(number.longValue());
        return header.toString();
    }

    /**
     * Helper method to read a row. Blank cells can be left out of the file, so the
     * position comes from the cell reference.
     */
    private List<Object> readRow(Element row, List<String> sharedStrings) throws IOException {
        List<Object> values = new ArrayList<>();
        for (Element cell : FileHelpers.childElements(row, "c")) {
            String reference = cell.getAttribute("r");
            int column = reference.isEmpty() ? values.size() : getColumnPosition(reference);
            while (values.size() <= column) {
                values.add(null);
            }
            values.set(column, parseCellValue(cell, sharedStrings));
        }
        return values;
    }

    /**
     * Column position of a cell reference, ex: 0 for "A1" and 27 for "AB5"
     */
    private static int getColumnPosition(String reference) throws IOException {
        int column = 0;
        int letters = 0;
        while (letters < reference.length() && reference.charAt(letters) >= 'A' && reference.charAt(letters) <= 'Z') {
            column = column * 26 + (reference.charAt(letters) - 'A' + 1);
            letters++;
            if (column > MAX_COLUMNS)
                break;
        }
        if (letters == 0 || column > MAX_COLUMNS) {
            throw new IOException("Invalid cell reference '" + reference + "'");
        }
        return column - 1;
    }

    /**
     * Helper method to read/parse the cell data into object. Only cells stored as
     * numbers are parsed, so text like "00123" is not changed.
     * <br>
     * 
     * @param cell          excel cell as xml element
     * @param sharedStrings excel strings file configuration
     * @return cell value as String, Long, Double, Boolean, LocalDate, LocalDateTime or
     *         null
     */
    private Object parseCellValue(Element cell, List<String> sharedStrings) {
        String type = cell.getAttribute("t");
        if ("inlineStr".equals(type)) {
            List<Element> inline = FileHelpers.childElements(cell, "is");
            return inline.isEmpty() ? null : emptyToNull(getRichText(inline.get(0)));
        }

        List<Element> valueNodes = FileHelpers.childElements(cell, "v");
        if (valueNodes.isEmpty())
            return null;
        String value = valueNodes.get(0).getTextContent();

        switch (type) {
            case "s":
                return emptyToNull(sharedStrings.get(Integer.parseInt(value.trim())));
            case "b":
                return "1".equals(value.trim()) || "true".equals(value.trim());
            case "str": // formula result
            case "e": // error, ex: #DIV/0!
                return emptyToNull(value);
            case "d":
                return parseIsoDate(value.trim());
            default:
                return value.isBlank() ? null : parseNumber(value.trim(), cell.getAttribute("s"));
        }
    }

    /**
     * Treats cells with empty text as blank cells.
     */
    private static String emptyToNull(String value) {
        return value.isEmpty() ? null : value;
    }

    /**
     * Text of a string item, either plain or split into formatted runs
     */
    private static String getRichText(Element item) {
        StringBuilder text = new StringBuilder();
        for (Element t : FileHelpers.childElements(item, "t")) {
            text.append(t.getTextContent());
        }
        for (Element run : FileHelpers.childElements(item, "r")) {
            for (Element t : FileHelpers.childElements(run, "t")) {
                text.append(t.getTextContent());
            }
        }
        return text.toString();
    }
}
