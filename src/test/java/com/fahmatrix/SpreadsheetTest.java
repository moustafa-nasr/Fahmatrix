package com.fahmatrix;

import static com.fahmatrix.DataFrameTest.column;
import static org.junit.jupiter.api.Assertions.*;

import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SpreadsheetTest {

    @TempDir
    Path dir;

    /**
     * Creates a zip file with a single entry and returns its path.
     */
    private String zip(String entry, String content) throws Exception {
        Path file = dir.resolve("in.zip");
        try (OutputStream out = Files.newOutputStream(file);
                ZipOutputStream zos = new ZipOutputStream(out)) {
            zos.putNextEntry(new ZipEntry(entry));
            zos.write(content.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        return file.toString();
    }

    /**
     * Reads a minimal XLSX file with the given row elements.
     */
    private DataFrame xlsx(String rows) throws Exception {
        return new DataFrame().readXlsx(zip("xl/worksheets/sheet1.xml",
                "<worksheet><sheetData>" + rows + "</sheetData></worksheet>"));
    }

    /**
     * Reads a minimal ODS file with the given row elements.
     */
    private DataFrame ods(String rows) throws Exception {
        return new DataFrame().readOds(zip("content.xml", "<office:document-content "
                + "xmlns:office=\"o\" xmlns:table=\"t\" xmlns:text=\"x\"><table:table>" + rows
                + "</table:table></office:document-content>"));
    }

    /**
     * ODS text cell.
     */
    private static String text(String s) {
        return "<table:table-cell office:value-type=\"string\"><text:p>" + s + "</text:p></table:table-cell>";
    }

    /**
     * Values that are easily changed by a round trip.
     */
    private static DataFrame sample() {
        DataFrame df = new DataFrame();
        df.addColumn("zeta", Arrays.asList("00123", null, "line1\nline2", " a  b "));
        df.addColumn("name", Arrays.asList(1.0, 2.5, null, 4.0));
        df.addColumn("age", Arrays.asList(null, true, "x", false));
        df.addColumn("city", Arrays.asList("a", "b", "c", "d"));
        df.addColumn("count", Arrays.asList(1, 2, null, -4));
        df.addColumn("day", Arrays.asList(LocalDate.of(2024, 2, 29), null, LocalDate.of(1900, 3, 1),
                LocalDate.of(9999, 12, 31)));
        df.addColumn("at", Arrays.asList(LocalDateTime.of(2024, 1, 31, 10, 15, 30), null,
                LocalDateTime.of(2024, 1, 31, 0, 0), LocalDateTime.of(1999, 12, 31, 23, 59, 59)));
        return df;
    }

    /**
     * Checks that a frame has the same columns, order and values as the sample.
     */
    private static void assertSample(DataFrame back) {
        assertEquals(sample().getColumnNames(), back.getColumnNames());
        for (String name : back.getColumnNames()) {
            assertEquals(column(sample(), name), column(back, name), name);
        }
        for (String name : List.of("name", "count", "day", "at")) {
            assertEquals(sample().schema().column(name), back.schema().column(name));
        }
    }

    @Test
    void xlsxRoundTrips() {
        String file = dir.resolve("out.xlsx").toString();
        sample().writeXlsx(file);
        assertSample(new DataFrame().readXlsx(file));
    }

    @Test
    void odsRoundTrips() {
        String file = dir.resolve("out.ods").toString();
        sample().writeOds(file);
        assertSample(new DataFrame().readOds(file));
    }

    @Test
    void xlsxUsesCellReferencesForSparseRows() throws Exception {
        DataFrame df = xlsx("<row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>a</t></is></c>"
                + "<c r=\"B1\" t=\"str\"><v>b</v></c></row>"
                + "<row r=\"2\"><c r=\"B2\"><v>2</v></c></row>"
                + "<row r=\"4\"><c r=\"A4\"><v>4</v></c><c r=\"C4\"><v>9</v></c></row>"
                + "<row r=\"5\"/>");
        assertEquals(List.of("a", "b", "Column3"), df.getColumnNames());
        assertEquals(Arrays.asList(null, null, 4L), column(df, "a"));
        assertEquals(Arrays.asList(2L, null, null), column(df, "b"));
        assertEquals(Arrays.asList(null, null, 9L), column(df, "Column3"));
    }

    @Test
    void xlsxDatesOutsideTheExcelRangeAreWrittenAsText() {
        DataFrame df = new DataFrame();
        df.addColumn("day", Arrays.asList(LocalDate.of(1800, 1, 1), LocalDate.of(1900, 2, 28)));
        String file = dir.resolve("old.xlsx").toString();
        df.writeXlsx(file);
        assertEquals(List.of("1800-01-01", "1900-02-28"), column(new DataFrame().readXlsx(file), "day"));
    }

    @Test
    void odsExpandsRepeatedRowsAndIgnoresTrailingBlanks() throws Exception {
        String blank = "<table:table-cell table:number-columns-repeated=\"1000\"/>";
        DataFrame df = ods("<table:table-row>" + text("a") + text("b") + blank + "</table:table-row>"
                + "<table:table-row table:number-rows-repeated=\"2\">" + text("x") + text("y") + blank
                + "</table:table-row>"
                + "<table:table-row table:number-rows-repeated=\"1048000\">" + blank + "</table:table-row>");
        assertEquals(List.of("a", "b"), df.getColumnNames());
        assertEquals(List.of("x", "x"), column(df, "a"));
    }

    @Test
    void odsKeepsMergedCellsAlignedAndSkipsComments() throws Exception {
        DataFrame df = ods("<table:table-row>" + text("a") + text("b") + text("c") + "</table:table-row>"
                + "<table:table-row>" + text("x") + "<table:covered-table-cell/>"
                + "<table:table-cell office:value-type=\"string\"><office:annotation><text:p>note</text:p>"
                + "</office:annotation><text:p>z</text:p></table:table-cell></table:table-row>");
        assertEquals(Arrays.asList((Object) null), column(df, "b"));
        assertEquals(List.of("z"), column(df, "c"));
    }

    @Test
    void readsBundledExamples() {
        for (DataFrame df : List.of(
                new DataFrame().readXlsx("examples/exampleFiles/small_data.xlsx"),
                new DataFrame().readXlsx("examples/exampleFiles/small_data-google.xlsx"),
                new DataFrame().readOds("examples/exampleFiles/small_data-google.ods"))) {
            assertFalse(df.getColumnNames().isEmpty());
            df.getColumnNames().forEach(df::getColumn);
        }
    }

    @Test
    void invalidFilesAreRejected() throws Exception {
        String file = zip("other.xml", "<x/>");
        assertThrows(UncheckedIOException.class, () -> new DataFrame().readXlsx(file));
        assertThrows(UncheckedIOException.class, () -> new DataFrame().readOds(file));
    }
}
