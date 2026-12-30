package com.fahmatrix;

import static org.junit.jupiter.api.Assertions.*;

import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvTest {

    @TempDir
    Path dir;

    /**
     * Writes the text to a file and reads it as CSV.
     */
    private DataFrame read(String csv) throws Exception {
        Path file = dir.resolve("in.csv");
        Files.writeString(file, csv);
        return new DataFrame().readCSV(file.toString());
    }

    /**
     * Short name for TestData.column.
     */
    private static List<Object> col(DataFrame df, String name) {
        return TestData.column(df, name);
    }

    @Test
    void quotedValuesWorkWhenHeaderIsNotQuoted() throws Exception {
        DataFrame df = read("name,age\n\"Smith, J\",30\n\"say \"\"hi\"\"\",31\n");
        assertEquals(List.of("Smith, J", "say \"hi\""), col(df, "name"));
        assertEquals(List.of(30, 31), col(df, "age"));
    }

    @Test
    void quotedFieldsMaySpanLines() throws Exception {
        DataFrame df = read("a,b\r\n\"x\r\ny\",2\r\nz,3\r\n");
        assertEquals(List.of("x\r\ny", "z"), col(df, "a"));
        assertEquals(List.of(2, 3), col(df, "b"));
    }

    @Test
    void emptyAndMissingTrailingCellsBecomeNull() throws Exception {
        DataFrame df = read("a,b,c\n1,,\n2,3\n4,5,6");
        assertEquals(List.of(1, 2, 4), col(df, "a"));
        assertEquals(Arrays.asList(null, 3, 5), col(df, "b"));
        assertEquals(Arrays.asList(null, null, 6), col(df, "c"));
    }

    @Test
    void leadingZerosKeepTheWholeColumnAsText() throws Exception {
        DataFrame df = read("zip,n\n00123,0\n10001,-5\n");
        assertEquals(List.of("00123", "10001"), col(df, "zip"));
        assertEquals(List.of(0, -5), col(df, "n"));
    }

    @Test
    void numbersThatDoNotFitAnIntBecomeLongs() throws Exception {
        DataFrame df = read("id\n9999999999\n99999999999999999999\n");
        assertEquals(List.of(9999999999L, "99999999999999999999"), col(df, "id"));
    }

    @Test
    void onlyPlainDecimalsAreParsedAsDoubles() throws Exception {
        DataFrame df = read("v\n1.5\n.5\n1.5e3\n1.5f\n+1.5\n1.2.3\n");
        assertEquals(List.of(1.5, 0.5, 1500.0, "1.5f", "+1.5", "1.2.3"), col(df, "v"));
    }

    @Test
    void detectsDelimitersOutsideQuotes() throws Exception {
        assertEquals(List.of(20), col(read("first|second\n10|20\n"), "second"));
        assertEquals(List.of(20), col(read("first\tsecond\n10\t20\n"), "second"));
        assertEquals(List.of(20), col(read("\"a,b,c\";second\n10;20\n"), "second"));
    }

    @Test
    void trimsUnquotedValuesOnlyAndAllowsSpaceBeforeQuotes() throws Exception {
        DataFrame df = read("a, b\n x , \" y,z \"\n5\" pipe,1\n");
        assertEquals(List.of("x", "5\" pipe"), col(df, "a"));
        assertEquals(List.of(" y,z ", 1), col(df, "b"));
    }

    @Test
    void duplicateAndBlankHeadersGetUniqueNames() throws Exception {
        DataFrame df = read("a,a,\n1,2,3\n");
        assertEquals(List.of("a", "a.1", "Column3"), TestData.columnNames(df));
        assertEquals(List.of(2), col(df, "a.1"));
    }

    @Test
    void skipsByteOrderMarkAndBlankLines() throws Exception {
        assertEquals(List.of(1, 2), col(read("\uFEFFa,b\n1,1\n\n2,2\n\n"), "a"));
    }

    @Test
    void emptyFileGivesEmptyFrame() throws Exception {
        assertEquals(List.of(), TestData.columnNames(read("")));
    }

    @Test
    void malformedInputIsReportedWithItsLine() {
        Exception extra = assertThrows(UncheckedIOException.class, () -> read("a,b\n1,2\n1,2,3\n"));
        assertTrue(extra.getMessage().contains("line 3"), extra.getMessage());
        Exception open = assertThrows(UncheckedIOException.class, () -> read("a,b\n1,2\n\"x,2\n3,4\n"));
        assertTrue(open.getMessage().contains("line 3"), open.getMessage());
    }

    @Test
    void invalidUtf8IsRejected() throws Exception {
        Path file = dir.resolve("latin1.csv");
        Files.write(file, "a\ncaf\u00e9\n".getBytes(StandardCharsets.ISO_8859_1));
        assertThrows(UncheckedIOException.class, () -> new DataFrame().readCSV(file.toString()));
    }

    @Test
    void roundTripsAwkwardValuesWithAndWithoutQuotes() throws Exception {
        List<Object> text = Arrays.asList("a,b", "c\"d", "e\nf", null, " g ", "\u0645\u0635\u0641\u0648\u0641\u0629");
        for (boolean quotes : new boolean[] { true, false }) {
            DataFrame df = new DataFrame();
            df.addColumn("te,xt", text);
            df.addColumn("n", Arrays.asList(1, 2.5, null, 4, 5, 6));
            String file = dir.resolve("out-" + quotes + ".csv").toString();
            df.writeCSV(file, ',', quotes);
            DataFrame back = new DataFrame().readCSV(file);
            assertEquals(text, col(back, "te,xt"));
            assertEquals(Arrays.asList(1, 2.5, null, 4, 5, 6), col(back, "n"));
        }
    }

    @Test
    void roundTripsNullsInASingleColumn() throws Exception {
        DataFrame df = new DataFrame();
        df.addColumn("a", Arrays.asList(1, null, 3));
        String file = dir.resolve("single.csv").toString();
        df.writeCSV(file);
        assertEquals(Arrays.asList(1, null, 3), col(new DataFrame().readCSV(file), "a"));
    }

    @Test
    void readsBundledExampleFiles() {
        DataFrame customers = new DataFrame().readCSV("examples/exampleFiles/customers-100000.csv");
        assertEquals(100000, customers.getColumn("Index").count());
        assertEquals(100000, customers.getColumn("Index").max().getAsDouble());
        for (String name : List.of("addresses.csv", "hurricanes.csv", "small_data.csv", "small_data.tsv",
                "snakes_count_10000.csv")) {
            DataFrame df = new DataFrame().readCSV("examples/exampleFiles/" + name);
            assertTrue(TestData.columnNames(df).size() > 1, name);
            TestData.columnNames(df).forEach(df::getColumn);
        }
    }
}
