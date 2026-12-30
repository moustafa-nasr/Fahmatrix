package com.fahmatrix;

import static com.fahmatrix.DataFrameTest.column;
import static org.junit.jupiter.api.Assertions.*;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonTest {

    @TempDir
    Path dir;

    /**
     * Writes the text to a file and reads it as JSON.
     */
    private DataFrame read(String json) throws Exception {
        Path file = dir.resolve("in.json");
        Files.writeString(file, json);
        return new DataFrame().readJson(file.toString());
    }

    @Test
    void parsesTypes() throws Exception {
        DataFrame df = read("[{\"i\": 1, \"d\": 1.5, \"e\": 1e3, \"b\": true, \"n\": null, \"s\": \"x\"}]");
        assertEquals(List.of(1L), column(df, "i"));
        assertEquals(List.of(1.5), column(df, "d"));
        assertEquals(List.of(1000.0), column(df, "e"));
        assertEquals(List.of(true), column(df, "b"));
        assertEquals(Arrays.asList((Object) null), column(df, "n"));
        assertEquals(List.of("x"), column(df, "s"));
    }

    @Test
    void missingKeysBecomeNullInTheRightRow() throws Exception {
        DataFrame df = read("[{\"a\": 1}, {\"b\": 2}, {\"a\": 3, \"b\": 4}]");
        assertEquals(Arrays.asList(1L, null, 3L), column(df, "a"));
        assertEquals(Arrays.asList(null, 2L, 4L), column(df, "b"));
    }

    @Test
    void stringsMayContainStructuralCharactersAndEscapes() throws Exception {
        DataFrame df = read("[{\"k:1\": \"}{,:\\\"\", \"u\": \"\\u0041\\n\\\\n\\/\"}]");
        assertEquals(List.of("}{,:\""), column(df, "k:1"));
        assertEquals(List.of("A\n\\n/"), column(df, "u"));
    }

    @Test
    void nestedValuesAreKeptAsJsonText() throws Exception {
        DataFrame df = read("[{\"a\": {\"x\": [1, \"]\"]}, \"b\": 2}]");
        assertEquals(List.of("{\"x\": [1, \"]\"]}"), column(df, "a"));
        assertEquals(List.of(2L), column(df, "b"));
    }

    @Test
    void malformedJsonIsRejected() {
        for (String bad : List.of("", "{\"a\": 1}", "[{\"a\": 1}", "[{\"a\": 1,}]", "[{\"a\" 1}]", "[1]",
                "[{\"a\": tru}]", "[{\"a\": \"x}]", "[{\"a\": [1}]", "[{\"a\": 1}] x", "[{\"a\": 01}]")) {
            assertThrows(UncheckedIOException.class, () -> read(bad), bad);
        }
    }

    @Test
    void roundTrips() throws Exception {
        DataFrame df = new DataFrame();
        List<Object> text = Arrays.asList("q\"\\\n\t\u0001", null, "}, {");
        df.addColumn("z", text);
        df.addColumn("a", Arrays.asList(1L, 2.5, false));
        String file = dir.resolve("out.json").toString();
        df.writeJson(file);
        DataFrame back = new DataFrame().readJson(file);
        assertEquals(List.of("z", "a"), back.getColumnNames());
        assertEquals(text, column(back, "z"));
        assertEquals(Arrays.asList(1L, 2.5, false), column(back, "a"));
    }

    @Test
    void nonFiniteNumbersAreWrittenAsNull() throws Exception {
        DataFrame df = new DataFrame();
        df.addColumn("a", Arrays.asList(Double.NaN, 1.0));
        String file = dir.resolve("nan.json").toString();
        df.writeJson(file);
        assertEquals(Arrays.asList(null, 1.0), column(new DataFrame().readJson(file), "a"));
    }

    @Test
    void readsBundledExample() {
        assertFalse(new DataFrame().readJson("examples/exampleFiles/small_data.json").getColumnNames().isEmpty());
    }
}
