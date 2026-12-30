package com.geo.smsautomation;

import java.util.*;

final class Rules {
    static final int MAX_BATCH = 25, MAX_DAY = 50, MAX_HOUR = 20, MAX_PARTS = 3;
    static final long GAP = 60_000L, HOUR = 3_600_000L, DAY = 86_400_000L, TIMEOUT = 900_000L;
    static String normalize(String raw) {
        if (raw == null) return null;
        String s = raw.trim().replace("\uFEFF", "").replaceAll("[\\s().-]", "");
        if (s.matches("09[0-9]{9}")) s = "+63" + s.substring(1);
        else if (s.matches("639[0-9]{9}")) s = "+" + s;
        else if (s.startsWith("00")) s = "+" + s.substring(2);
        if (!s.matches("\\+?[1-9][0-9]{7,14}")) return null;
        return s;
    }
    static final class Parsed {
        final LinkedHashSet<String> numbers = new LinkedHashSet<>();
        int invalid, duplicate;
    }
    static Parsed parse(String value) {
        Parsed result = new Parsed();
        for (String line : value.split("[\\r\\n,;]+")) {
            if (line.trim().isEmpty()) continue;
            String n = normalize(line);
            if (n == null) result.invalid++;
            else if (!result.numbers.add(n)) result.duplicate++;
        }
        return result;
    }
}
