package com.fahmatrix.Helpers;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fahmatrix.Helpers.ExcelDates.Format;

class ExcelDatesTest {

    @Test
    void recognisesDateFormats() {
        for (String code : List.of("yyyy-mm-dd", "d/m/yy", "mmm", "[$-409]d\\-mmm\\-yy;@", "dd \"hours\" mm")) {
            assertEquals(Format.DATE, ExcelDates.customFormat(code), code);
        }
        for (String code : List.of("yyyy-mm-dd hh:mm", "m/d/yy h:mm AM/PM")) {
            assertEquals(Format.DATE_TIME, ExcelDates.customFormat(code), code);
        }
        for (String code : List.of("General", "0.00", "#,##0 \"days\"", "[Red]0.0", "0;\"yd\"", "h:mm", "mm:ss",
                "[h]:mm:ss", "0.00E+00", "@", "_-* #,##0_d")) {
            assertEquals(Format.NUMBER, ExcelDates.customFormat(code), code);
        }
        assertEquals(Format.DATE, ExcelDates.builtInFormat(14));
        assertEquals(Format.DATE_TIME, ExcelDates.builtInFormat(22));
        assertEquals(Format.NUMBER, ExcelDates.builtInFormat(0));
        assertEquals(Format.NUMBER, ExcelDates.builtInFormat(20));
    }

    @Test
    void longFormatsAreCheckedQuickly() {
        for (String part : List.of("[", "[h", "\"", "\\", "_")) {
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> ExcelDates.customFormat("yy" + part.repeat(100_000)),
                    part);
        }
    }

    @Test
    void convertsSerialNumbers() {
        assertEquals(LocalDate.of(1900, 1, 1), ExcelDates.fromSerial(1, Format.DATE, false));
        assertEquals(LocalDate.of(1900, 2, 28), ExcelDates.fromSerial(59, Format.DATE, false));
        assertEquals(LocalDate.of(1900, 3, 1), ExcelDates.fromSerial(61, Format.DATE, false));
        assertEquals(LocalDate.of(2024, 1, 1), ExcelDates.fromSerial(45292, Format.DATE, false));
        assertEquals(LocalDate.of(2024, 1, 1), ExcelDates.fromSerial(43830, Format.DATE, true));
        assertEquals(LocalDateTime.of(2024, 1, 1, 12, 0), ExcelDates.fromSerial(45292.5, Format.DATE_TIME, false));
    }

    @Test
    void keepsTheTimeWhenTheFormatHidesIt() {
        assertEquals(LocalDateTime.of(2024, 1, 1, 12, 0), ExcelDates.fromSerial(45292.5, Format.DATE, false));
    }

    @Test
    void invalidDatesStayNumbers() {
        for (double serial : new double[] { -1, 0.5, 60, 2958466 }) {
            assertEquals(serial, ExcelDates.fromSerial(serial, Format.DATE, false));
        }
        assertEquals(5.0, ExcelDates.fromSerial(5, Format.NUMBER, false));
    }
}
