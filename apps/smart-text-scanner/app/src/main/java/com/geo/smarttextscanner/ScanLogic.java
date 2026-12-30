package com.geo.smarttextscanner;

import java.util.*;

/** Pure processing helpers. OCR line order and manual-capture semantics are preserved. */
public final class ScanLogic {
    private ScanLogic() {}
    public static String join(String delimiter,Iterable<String> values) {
        StringBuilder out=new StringBuilder();boolean first=true;
        for(String value:values){if(!first)out.append(delimiter);out.append(value);first=false;}
        return out.toString();
    }
    public static int interval(int base, long duration, int stable, boolean adaptive, boolean saver) {
        int n = Math.max(150, Math.min(3000, base));
        if (adaptive) n = (int)Math.min(3000, Math.max(n, duration * 2 + (stable >= 3 ? 200 : 0)));
        return saver ? Math.min(5000, Math.max(1000, n * 2)) : n;
    }
    public static String normalize(String s) {
        return s.trim().replaceAll("[\\t\\p{Zs}]+", " ").replaceAll(" +([,.;:!?])", "$1");
    }
    public static List<String> lines(String s) {
        return new ArrayList<>(Arrays.asList(s.split("\\r\\n|\\n|\\r|\\u0085|\\u2028|\\u2029", -1)));
    }
    public static String clean(String s) {
        List<String> out = lines(s);
        for (int i=0;i<out.size();i++) out.set(i, normalize(out.get(i)));
        return join("\n", out);
    }
    /** In scroll mode only suffix/prefix overlap is removed, so distant repeated text survives. */
    public static List<String> scrollMerge(List<String> history, List<String> frame) {
        List<String> h = new ArrayList<>(history);
        while (!h.isEmpty() && h.get(h.size()-1).trim().isEmpty()) h.remove(h.size()-1);
        for (int k=Math.min(Math.min(h.size(),frame.size()), 200); k>0;k--) {
            boolean same=true;
            for (int i=0;i<k;i++) if (TextMerger.similarity(h.get(h.size()-k+i),frame.get(i)) < .9) {same=false;break;}
            if (same && (k>1 || k==frame.size() || frame.get(0).length()>=12))
                return new ArrayList<>(frame.subList(k,frame.size()));
        }
        return new ArrayList<>(frame);
    }
    public static String paragraph(List<String> lines) {
        StringBuilder b=new StringBuilder();
        for (String raw:lines) {
            String s=raw.trim();
            if (s.isEmpty()) { if(b.length()>0 && b.charAt(b.length()-1)!='\n') b.append("\n\n"); continue; }
            if (b.length()>0 && b.charAt(b.length()-1)!='\n') {
                if (b.charAt(b.length()-1)=='-' && Character.isLowerCase(s.charAt(0))) b.setLength(b.length()-1);
                else if (s.matches("^([-•*]|[0-9]+[.)])\\s+.*")) b.append('\n');
                else b.append(' ');
            }
            b.append(s);
        }
        return b.toString();
    }
    public static int words(String s) { String t=s.replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", ""); return t.isEmpty()?0:t.split("[\\s\\p{Z}]+").length; }
    public static int characters(String s) { return s.codePointCount(0,s.length()); }
    /** Literal find/replace; no accidental regex or replacement metacharacter interpretation. */
    public static String replace(String s,String needle,String replacement) {return needle.isEmpty()?s:s.replace(needle,replacement);}
    public static String safeFolder(String s) {return s.trim().replaceAll("[^\\p{L}\\p{N} _-]","_").replaceAll(" +"," ");}
}
