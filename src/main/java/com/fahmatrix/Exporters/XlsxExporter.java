package com.fahmatrix.Exporters;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import com.fahmatrix.Helpers.ExcelDates;
import com.fahmatrix.Helpers.FileHelpers;

/**
 * Writes data to a Microsoft Excel XLSX file with a single sheet.
 * <br>
 * The first row holds the column names.
 */
public class XlsxExporter {

    private static final String DATE_STYLE = "1"; // position in cellXfs of styles.xml
    private static final String DATE_TIME_STYLE = "2";

    private String filePath;

    private Map<String, List<Object>> columns;
    private List<String> sharedStrings;
    private Map<String, Integer> stringIndexMap;

    /**
     * Constructs a new XlsxExporter instance with the specified file name.
     * <br>
     * 
     * @param filePath the file name to export
     */
    public XlsxExporter(String filePath) {
        this.filePath = filePath;
    }

    /**
     * Returns the file name associated with this OdsExporter instance.
     *
     * @return the file name
     */
    public String getFilePath() {
        return filePath;
    }

    /**
     * Sets the file name for this CsvExporter instance.
     *
     * @param fileName the new file name
     */
    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    /**
     * Save data to Xlsx file
     * <br>
     *
     * @param columns Map of column names to values
     * @throws IOException                  if failed to write to file
     * @throws ParserConfigurationException if a DocumentBuilder can't be created
     * @throws TransformerException         if the data can't be converted to XML
     */
    public void saveXLSX(Map<String, List<Object>> columns)
            throws IOException, ParserConfigurationException, TransformerException {
        this.columns = new LinkedHashMap<>(columns); // keeps the column order
        this.sharedStrings = new ArrayList<>();
        this.stringIndexMap = new HashMap<>();

        try (FileOutputStream fos = new FileOutputStream(filePath);
                ZipOutputStream zos = new ZipOutputStream(fos)) {

            // Build shared strings first
            buildSharedStrings();

            // Write all XML files to ZIP
            writeContentTypes(zos);
            writeRels(zos);
            writeWorkbook(zos);
            writeWorkbookRels(zos);
            writeSharedStrings(zos);
            writeStyles(zos);
            writeSheet(zos);
        }
    }

    /**
     * Builds the shared strings for the XLSX file, including column headers and
     * data values.
     * This method populates the `sharedStrings` list with unique string values and
     * creates an index map (`stringIndexMap`) to store the corresponding indices of
     * each string in the `sharedStrings` list.
     * <br>
     * 
     * @see #saveXLSX(Map)
     */
    private void buildSharedStrings() {
        Set<String> uniqueStrings = new HashSet<>();

        // Add column headers
        for (String columnName : columns.keySet()) {
            uniqueStrings.add(columnName);
        }

        // Add all string values from data
        for (List<Object> columnData : columns.values()) {
            for (Object value : columnData) {
                if (value != null && !(value instanceof Number) && !(value instanceof Boolean)
                        && !ExcelDates.isSupported(value)) {
                    uniqueStrings.add(value.toString());
                }
            }
        }

        // Build index map
        int index = 0;
        for (String str : uniqueStrings) {
            sharedStrings.add(str);
            stringIndexMap.put(str, index++);
        }
    }

    /**
     * Writes the [Content_Types].xml file to the ZIP archive.
     * This file contains metadata about the contents of the XLSX file, including
     * the types and locations of each part.
     * 
     * @param zos the ZipOutputStream instance used to write the file
     * @throws IOException if an error occurs while writing the file
     */
    private void writeContentTypes(ZipOutputStream zos) throws IOException {
        zos.putNextEntry(new ZipEntry("[Content_Types].xml"));

        String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">\n" +
                "  <Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>\n"
                +
                "  <Default Extension=\"xml\" ContentType=\"application/xml\"/>\n" +
                "  <Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>\n"
                +
                "  <Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>\n"
                +
                "  <Override PartName=\"/xl/sharedStrings.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml\"/>\n"
                +
                "  <Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>\n"
                +
                "</Types>";

        zos.write(contentTypes.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    /**
     * Writes the _rels/.rels file to the ZIP archive.
     * This file contains relationships between parts of the XLSX file, such as
     * workbook, worksheets, and shared strings.
     * <br>
     *
     * @param zos the ZipOutputStream instance used to write the file
     * @throws IOException if an error occurs while writing the file
     */
    private void writeRels(ZipOutputStream zos) throws IOException {
        zos.putNextEntry(new ZipEntry("_rels/.rels"));

        String rels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">\n" +
                "  <Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>\n"
                +
                "</Relationships>";

        zos.write(rels.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    /**
     * Writes the xl/workbook.xml file to the ZIP archive.
     * This file contains metadata about the workbook, including its name and sheet
     * information.
     * <br>
     * 
     * @param zos the ZipOutputStream instance used to write the file
     * @throws IOException if an error occurs while writing the file
     */
    private void writeWorkbook(ZipOutputStream zos) throws IOException {
        zos.putNextEntry(new ZipEntry("xl/workbook.xml"));

        String workbook = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">\n"
                +
                "  <sheets>\n" +
                "    <sheet name=\"Sheet1\" sheetId=\"1\" r:id=\"rId1\"/>\n" +
                "  </sheets>\n" +
                "</workbook>";

        zos.write(workbook.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    /**
     * Writes the workbook relationships to the ZIP archive.
     * This file contains metadata about the workbook, including its name and sheet
     * information.
     * <br>
     * 
     * @param zos the ZipOutputStream instance used to write the file
     * @throws IOException if an error occurs while writing the file
     */
    private void writeWorkbookRels(ZipOutputStream zos) throws IOException {
        zos.putNextEntry(new ZipEntry("xl/_rels/workbook.xml.rels"));

        String workbookRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">\n" +
                "  <Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>\n"
                +
                "  <Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings\" Target=\"sharedStrings.xml\"/>\n"
                +
                "  <Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>\n"
                +
                "</Relationships>";

        zos.write(workbookRels.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    /**
     * Writes the xl/sharedStrings.xml file to the ZIP archive.
     * This file contains a list of unique strings used in the workbook, including
     * column headers and data values.
     * <br>
     * 
     * @param zos the ZipOutputStream instance used to write the file
     * @throws IOException if an error occurs while writing the file
     */
    private void writeSharedStrings(ZipOutputStream zos)
            throws IOException, ParserConfigurationException, TransformerException {
        zos.putNextEntry(new ZipEntry("xl/sharedStrings.xml"));

        Document doc = FileHelpers.createSecureDocumentBuilderFactory().newDocumentBuilder().newDocument();

        Element sst = doc.createElement("sst");
        sst.setAttribute("xmlns", "http://schemas.openxmlformats.org/spreadsheetml/2006/main");
        sst.setAttribute("count", String.valueOf(sharedStrings.size()));
        sst.setAttribute("uniqueCount", String.valueOf(sharedStrings.size()));
        doc.appendChild(sst);

        for (String str : sharedStrings) {
            Element si = doc.createElement("si");
            Element t = doc.createElement("t");
            t.setTextContent(str);
            if (!str.equals(str.strip())) {
                t.setAttribute("xml:space", "preserve");
            }
            si.appendChild(t);
            sst.appendChild(si);
        }

        writeDocumentToZip(doc, zos);
        zos.closeEntry();
    }

    /**
     * Writes the xl/styles.xml file to the ZIP archive.
     * <br>
     * 
     * @param zos the ZipOutputStream instance used to write the file
     * @throws IOException if an error occurs while writing the file
     */
    private void writeStyles(ZipOutputStream zos) throws IOException {
        zos.putNextEntry(new ZipEntry("xl/styles.xml"));

        String styles = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" +
                "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n" +
                "  <numFmts count=\"0\"/>\n" +
                "  <fonts count=\"1\">\n" +
                "    <font>\n" +
                "      <sz val=\"11\"/>\n" +
                "      <name val=\"Calibri\"/>\n" +
                "    </font>\n" +
                "  </fonts>\n" +
                "  <fills count=\"1\">\n" +
                "    <fill>\n" +
                "      <patternFill patternType=\"none\"/>\n" +
                "    </fill>\n" +
                "  </fills>\n" +
                "  <borders count=\"1\">\n" +
                "    <border>\n" +
                "      <left/>\n" +
                "      <right/>\n" +
                "      <top/>\n" +
                "      <bottom/>\n" +
                "      <diagonal/>\n" +
                "    </border>\n" +
                "  </borders>\n" +
                "  <cellStyleXfs count=\"1\">\n" +
                "    <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/>\n" +
                "  </cellStyleXfs>\n" +
                "  <cellXfs count=\"3\">\n" +
                "    <xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>\n" +
                "    <xf numFmtId=\"14\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>\n" +
                "    <xf numFmtId=\"22\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>\n" +
                "  </cellXfs>\n" +
                "</styleSheet>";

        zos.write(styles.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    /**
     * Writes the xl/worksheets/sheet1.xml file to the ZIP archive.
     * <br>
     * 
     * @param zos the ZipOutputStream instance used to write the file
     * @throws IOException                  if an error occurs while writing the
     *                                      file
     * @throws ParserConfigurationException if a problem occurs while creating a
     *                                      DocumentBuilder
     * @throws TransformerException         if a problem occurs while transforming
     *                                      data into XML
     */
    private void writeSheet(ZipOutputStream zos)
            throws IOException, ParserConfigurationException, TransformerException {
        zos.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));

        Document doc = FileHelpers.createSecureDocumentBuilderFactory().newDocumentBuilder().newDocument();

        Element worksheet = doc.createElement("worksheet");
        worksheet.setAttribute("xmlns", "http://schemas.openxmlformats.org/spreadsheetml/2006/main");
        worksheet.setAttribute("xmlns:r", "http://schemas.openxmlformats.org/officeDocument/2006/relationships");
        doc.appendChild(worksheet);

        Element sheetData = doc.createElement("sheetData");
        worksheet.appendChild(sheetData);

        List<String> columnNames = new ArrayList<>(columns.keySet());
        int maxRows = columns.values().stream().mapToInt(List::size).max().orElse(0);

        // Write header row
        Element headerRow = doc.createElement("row");
        headerRow.setAttribute("r", "1");
        sheetData.appendChild(headerRow);

        for (int col = 0; col < columnNames.size(); col++) {
            String cellRef = getCellReference(col, 0);
            Element cell = doc.createElement("c");
            cell.setAttribute("r", cellRef);
            cell.setAttribute("t", "s"); // string type

            Element value = doc.createElement("v");
            value.setTextContent(String.valueOf(stringIndexMap.get(columnNames.get(col))));
            cell.appendChild(value);
            headerRow.appendChild(cell);
        }

        // Write data rows
        for (int row = 0; row < maxRows; row++) {
            Element dataRow = doc.createElement("row");
            dataRow.setAttribute("r", String.valueOf(row + 2));
            sheetData.appendChild(dataRow);

            for (int col = 0; col < columnNames.size(); col++) {
                String columnName = columnNames.get(col);
                List<Object> columnData = columns.get(columnName);

                if (row < columnData.size()) {
                    Object cellValue = columnData.get(row);
                    if (cellValue != null && !FileHelpers.isNonFinite(cellValue)) {
                        String cellRef = getCellReference(col, row + 1);
                        Element cell = doc.createElement("c");
                        cell.setAttribute("r", cellRef);

                        Element value = doc.createElement("v");

                        if (cellValue instanceof Number) {
                            // Numeric value
                            value.setTextContent(cellValue.toString());
                        } else if (cellValue instanceof Boolean) {
                            cell.setAttribute("t", "b");
                            value.setTextContent((Boolean) cellValue ? "1" : "0");
                        } else if (ExcelDates.isSupported(cellValue)) {
                            cell.setAttribute("s", cellValue instanceof LocalDate ? DATE_STYLE : DATE_TIME_STYLE);
                            value.setTextContent(ExcelDates.toSerial(cellValue));
                        } else {
                            // String value
                            cell.setAttribute("t", "s");
                            Integer stringIndex = stringIndexMap.get(cellValue.toString());
                            value.setTextContent(String.valueOf(stringIndex != null ? stringIndex : 0));
                        }

                        cell.appendChild(value);
                        dataRow.appendChild(cell);
                    }
                }
            }
        }

        writeDocumentToZip(doc, zos);
        zos.closeEntry();
    }

    /**
     * Returns a string representation of the cell reference at the specified column
     * and row.
     * <br>
     * 
     * @param col the column index (0-based)
     * @param row the row index (1-based)
     * @return a string representation of the cell reference in the format "A1",
     *         "B2", etc.
     */
    private String getCellReference(int col, int row) {
        StringBuilder colRef = new StringBuilder();
        int colNum = col;
        while (colNum >= 0) {
            colRef.insert(0, (char) ('A' + (colNum % 26)));
            colNum = colNum / 26 - 1;
            if (colNum < 0)
                break;
        }
        return colRef.toString() + (row + 1);
    }

    /**
     * Writes the content of a Document object to a ZipOutputStream.
     * <br>
     * 
     * @param doc the Document object to write
     * @param zos the ZipOutputStream to write to
     * @throws TransformerException if a transformation exception occurs
     */
    private void writeDocumentToZip(Document doc, ZipOutputStream zos) throws TransformerException {
        TransformerFactory transformerFactory = FileHelpers.createSecureTransformerFactory();
        Transformer transformer = transformerFactory.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.STANDALONE, "yes");

        DOMSource source = new DOMSource(doc);
        StreamResult result = new StreamResult(zos);
        transformer.transform(source, result);
    }
}