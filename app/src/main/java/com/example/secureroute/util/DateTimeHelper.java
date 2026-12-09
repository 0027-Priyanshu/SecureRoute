package com.example.secureroute.util;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public final class DateTimeHelper {

    private DateTimeHelper() {}

    public static String formatShort(String isoTimestamp) {
        Date parsed = parseIsoUtc(isoTimestamp);
        if (parsed == null) {
            return isoTimestamp == null ? "—" : isoTimestamp;
        }
        SimpleDateFormat out = new SimpleDateFormat("MMM d, HH:mm", Locale.US);
        out.setTimeZone(TimeZone.getDefault());
        return out.format(parsed);
    }

    public static String formatFull(String isoTimestamp) {
        Date parsed = parseIsoUtc(isoTimestamp);
        if (parsed == null) {
            return isoTimestamp == null ? "—" : isoTimestamp;
        }
        SimpleDateFormat out = new SimpleDateFormat("MMM d, yyyy • HH:mm:ss", Locale.US);
        out.setTimeZone(TimeZone.getDefault());
        return out.format(parsed);
    }

    static Date parseIsoUtc(String isoTimestamp) {
        if (isoTimestamp == null || isoTimestamp.trim().isEmpty()) {
            return null;
        }
        String normalized = isoTimestamp.trim();
        // Strip fractional seconds beyond milliseconds if present (e.g., microseconds from Postgres)
        int dotIdx = normalized.indexOf('.');
        int zIdx = normalized.indexOf('Z', dotIdx >= 0 ? dotIdx : 0);
        if (dotIdx >= 0 && zIdx > dotIdx) {
            String frac = normalized.substring(dotIdx + 1, zIdx);
            if (frac.length() > 3) {
                frac = frac.substring(0, 3);
            } else {
                while (frac.length() < 3) {
                    frac += "0";
                }
            }
            normalized = normalized.substring(0, dotIdx + 1) + frac + "Z";
            return tryParse(normalized, "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");
        }
        if (normalized.endsWith("Z")) {
            return tryParse(normalized, "yyyy-MM-dd'T'HH:mm:ss'Z'");
        }
        return null;
    }

    private static Date tryParse(String value, String pattern) {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat(pattern, Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
            return fmt.parse(value);
        } catch (ParseException e) {
            return null;
        }
    }
}
