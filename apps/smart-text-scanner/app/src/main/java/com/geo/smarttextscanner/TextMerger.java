package com.geo.smarttextscanner;
import java.util.*;

/** Stitches OCR frames; repeated lines outside the overlap are kept. */
public final class TextMerger {
    public static double similarity(String a, String b) {
        a = a.trim().replaceAll("\\s+", " "); b = b.trim().replaceAll("\\s+", " ");
        if (a.equals(b)) return 1;
        // Very large non-identical frames are conservatively treated as different,
        // instead of blocking the UI on quadratic edit distance or dropping new text.
        if (a.length() > 4096 || b.length() > 4096) return 0;
        int max = Math.max(a.length(), b.length());
        if (max == 0) return 1;
        int[] d = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) d[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int diag = d[0]; d[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int up = d[j];
                d[j] = Math.min(Math.min(up + 1, d[j - 1] + 1), diag + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                diag = up;
            }
        }
        return 1 - (double) d[b.length()] / max;
    }
    private static boolean match(List<String> a, int i, List<String> b, int j, int n) {
        for (int k = 0; k < n; k++) if (similarity(a.get(i + k), b.get(j + k)) < 0.9) return false;
        return true;
    }
    /** Returns only the lines of frame that should be appended to history. */
    public static List<String> newLines(List<String> history, List<String> frame) {
        int h = history.size(), f = frame.size();
        for (int i = Math.max(0, h - 200); i + f <= h; i++)
            if (match(history, i, frame, 0, f)) return new ArrayList<>();
        for (int k = Math.min(h, f); k > 0; k--)
            for (int s = 0; s <= Math.min(2, f - k); s++)
                if ((k > 1 || frame.get(s).length() >= 12) && match(history, h - k, frame, s, k))
                    return new ArrayList<>(frame.subList(s + k, f));
        return new ArrayList<>(frame);
    }
}
