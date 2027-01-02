package com.fahmatrix.Helpers;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Excel stores dates as the number of days since an epoch, only the cell format
 * tells them apart from other numbers.
 */
public final class ExcelDates {

    /** What a number format shows. */
    public enum Format {
        /** Anything but a date, including times without a date. */
        NUMBER,
        /** A date without a time. */
        DATE,
        /** A date with a time. */
        DATE_TIME
    }

    // Files can come from anyone, so these patterns must not backtrack on long texts
    private static final Pattern NOT_SHOWN_AS_DATE = Pattern
            .compile("\"[^\"]*\"|\\\\.|[_*].|\\[[^\\[\\]]*\\]"); // texts, spacing, colors and locales
    private static final Pattern DURATION = Pattern.compile("\\[(?:h++|m++|s++)\\]", Pattern.CASE_INSENSITIVE);

    private static final LocalDate EPOCH_1900 = LocalDate.of(1899, 12, 30);
    private static final LocalDate EPOCH_1904 = LocalDate.of(1904, 1, 1);
    private static final LocalDate FIRST_RELIABLE_DATE = LocalDate.of(1900, 3, 1);
    private static final double MAX_SERIAL = 2958466; // after 9999-12-31
    private static final double MILLIS_PER_DAY = 86_400_000;

    /**
     * Only static methods.
     */
    private ExcelDates() {
    }

    /**
     * Find what a built-in number format shows
     * <br>
     * 
     * @param id format id
     * @return the kind of format
     */
    public static Format builtInFormat(int id) {
        if (id == 22) {
            return Format.DATE_TIME;
        }
        boolean eastAsianDate = (id >= 27 && id <= 31) || id == 36 || (id >= 50 && id <= 54) || id == 57 || id == 58;
        return (id >= 14 && id <= 17) || eastAsianDate ? Format.DATE : Format.NUMBER;
    }

    /**
     * Find what a custom number format shows
     * <br>
     * 
     * @param code format code, ex: "yyyy-mm-dd hh:mm"
     * @return the kind of format
     */
    public static Format customFormat(String code) {
        String letters = NOT_SHOWN_AS_DATE.matcher(code).replaceAll("").toLowerCase(Locale.ROOT);
        int nextSection = letters.indexOf(';');
        if (nextSection >= 0) {
            letters = letters.substring(0, nextSection);
        }
        if (letters.trim().equals("general")) {
            return Format.NUMBER;
        }
        boolean hasTime = letters.contains("h") || letters.contains("s");
        // "m" stands for minutes next to hours or seconds
        boolean hasDate = letters.contains("y") || letters.contains("d") || (letters.contains("m") && !hasTime);
        if (!hasDate || DURATION.matcher(code).find()) {
            return Format.NUMBER; // times and durations
        }
        return hasTime ? Format.DATE_TIME : Format.DATE;
    }

    /**
     * Convert a date cell
     * <br>
     * 
     * @param serial   cell value
     * @param format   what the cell format shows
     * @param date1904 true if the workbook counts from 1904
     * @return LocalDate or LocalDateTime, or the same number if it is not a valid date
     */
    public static Object fromSerial(double serial, Format format, boolean date1904) {
        // Excel has a 29 February 1900 that never existed, days before it are shifted by one
        boolean valid = serial < MAX_SERIAL && (date1904 ? serial >= 0 : serial >= 1 && Math.floor(serial) != 60);
        if (format == Format.NUMBER || !valid) {
            return serial;
        }
        LocalDate epoch = date1904 ? EPOCH_1904 : EPOCH_1900;
        if (!date1904 && serial < 60) {
            epoch = epoch.plusDays(1);
        }
        long days = (long) Math.floor(serial);
        LocalDateTime dateTime = epoch.plusDays(days).atStartOfDay()
                .plus(Duration.ofMillis(Math.round((serial - days) * MILLIS_PER_DAY)));

        boolean dateOnly = format == Format.DATE && dateTime.toLocalTime().equals(LocalTime.MIDNIGHT);
        return dateOnly ? (Object) dateTime.toLocalDate() : dateTime;
    }

    /**
     * Check if a value can be stored as an Excel date
     * <br>
     * 
     * @param value cell value
     * @return true for dates from March 1900 until year 9999
     */
    public static boolean isSupported(Object value) {
        LocalDate date = null;
        if (value instanceof LocalDate day) {
            date = day;
        } else if (value instanceof LocalDateTime dateTime) {
            date = dateTime.toLocalDate();
        }
        return date != null && !date.isBefore(FIRST_RELIABLE_DATE) && date.getYear() <= 9999;
    }

    /**
     * Convert a date to the number that Excel stores, counting from 1900
     * <br>
     * 
     * @param value a supported LocalDate or LocalDateTime
     * @return text of the cell value
     */
    public static String toSerial(Object value) {
        if (value instanceof LocalDateTime dateTime) {
            long days = dateTime.toLocalDate().toEpochDay() - EPOCH_1900.toEpochDay();
            return String.valueOf(days + dateTime.toLocalTime().toNanoOfDay() / (MILLIS_PER_DAY * 1_000_000));
        }
        return String.valueOf(((LocalDate) value).toEpochDay() - EPOCH_1900.toEpochDay());
    }
}
