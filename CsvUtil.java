package com.retailmanagement.util;

import java.util.List;

public final class CsvUtil {
    private CsvUtil() { }

    public static String toCsv(List<String> columns, List<List<Object>> rows) {
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append(String.join(",", columns.stream().map(CsvUtil::esc).toList())).append("\r\n");
        for (List<Object> r : rows) {
            sb.append(String.join(",", r.stream().map(v -> esc(v == null ? "" : v.toString())).toList())).append("\r\n");
        }
        return sb.toString();
    }

    /** Escapes quotes and neutralises spreadsheet formula injection (=,+,-,@ prefixes). */
    private static String esc(String s) {
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0 && !s.matches("-?\\d+(\\.\\d+)?")) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
