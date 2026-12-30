package com.geo.smarttextscanner;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
public class PureRegression {
    private static int tests;
    private static void check(String name,boolean ok){if(!ok)throw new AssertionError(name);tests++;System.out.println("PASS: "+name);}
    public static void main(String[] args)throws Exception{
        check("Original overlap regression",TextMerger.newLines(List.of("one","two"),List.of("one","two","three")).equals(List.of("three")));
        check("Original duplicate regression",TextMerger.newLines(List.of("one","two"),List.of("one","two")).isEmpty());
        check("Manual/no-history capture",TextMerger.newLines(List.of(),List.of("a","a")).equals(List.of("a","a")));
        check("Exact similarity",TextMerger.similarity("a b","a  b")==1);
        check("Fuzzy similarity",TextMerger.similarity("1234567890","1234567891")>=.9);
        check("Empty frame similarity",TextMerger.similarity("","")==1);
        check("Long exact duplicate",TextMerger.similarity("a".repeat(5000),"a".repeat(5000))==1);
        check("Long different tail not falsely equal",TextMerger.similarity("a".repeat(5000),"a".repeat(4999)+"b")<.9);
        check("Scroll overlap",ScanLogic.scrollMerge(List.of("first","next long line here"),List.of("next long line here","new")).equals(List.of("new")));
        check("Scroll distant repeated text kept",ScanLogic.scrollMerge(List.of("Repeat passage","different passage"),List.of("Repeat passage")).equals(List.of("Repeat passage")));
        check("Scroll exact frame duplicate",ScanLogic.scrollMerge(List.of("x","y"),List.of("x","y")).isEmpty());
        check("Scroll trailing blank handled",ScanLogic.scrollMerge(List.of("prefix","long matching line",""),List.of("long matching line","new")).equals(List.of("new")));
        check("Fixed 500 ms original default",ScanLogic.interval(500,100,0,false,false)==500);
        check("Adaptive interval responds to latency",ScanLogic.interval(500,700,0,true,false)==1400);
        check("Battery interval expands",ScanLogic.interval(500,100,0,true,true)>=1000);
        check("Battery cadence upper bound",ScanLogic.interval(3000,20000,3,true,true)<=5000);
        check("Cleanup punctuation",ScanLogic.clean("Hello  ,  world !").equals("Hello, world!"));
        check("Cleanup preserves newlines",ScanLogic.clean("first\nsecond\n").equals("first\nsecond\n"));
        check("Paragraph hyphen stitching",ScanLogic.paragraph(List.of("recon-","struction test")).equals("reconstruction test"));
        check("Paragraph list retained",ScanLogic.paragraph(List.of("title","1. item")).equals("title\n1. item"));
        check("Word count whitespace",ScanLogic.words("  kamusta\nworld  ")==2);
        check("Unicode code point count",ScanLogic.characters("A😀")==2);
        check("Empty words",ScanLogic.words("   ")==0);
        check("Literal replace",ScanLogic.replace("a.$a.$",".$","$").equals("a$a$"));
        check("Empty replace no-op",ScanLogic.replace("abc","","X").equals("abc"));
        check("Safe folder traversal",!ScanLogic.safeFolder("../secret").contains("/"));
        EditorHistory h=new EditorHistory();h.record("","a");h.record("a","ab");
        check("Undo last edit",h.undo("ab").equals("a"));check("Undo second edit",h.undo("a").equals(""));
        check("Redo last",h.redo("").equals("a"));h.record("a","new");check("New edit clears redo",h.redo("new").equals("new"));
        h.clear();check("New session clears undo",h.undo("fresh").equals("fresh"));
        for(int i=0;i<100;i++)h.record(""+i,""+(i+1));int count=0;String current="100";for(int i=0;i<100;i++){String next=h.undo(current);if(!next.equals(current))count++;current=next;}
        check("Undo capacity bounded",count==40);
        check("JSON quote escaping",ExportFormats.json("a\"b\\c\n").equals("\"a\\\"b\\\\c\\n\""));
        check("CSV quote escaping",ExportFormats.csv("a,\"b\"").contains("\"a,\"\"b\"\"\""));
        check("CSV formula neutralized",ExportFormats.csv("=1+1").contains("'=1+1"));
        check("CSV preserves multiline",ExportFormats.csv("a\nb").contains("2,\"b\""));
        check("XML escapes content",ExportFormats.xml("a<&>\u0001").equals("a&lt;&amp;&gt;"));
        Path out=Path.of(args[0]);String sample="Kamusta, mundo!\n日本語 & <test> 😀\n=1+1";
        Files.writeString(out.resolve("sample.json"),"{\"text\":"+ExportFormats.json(sample)+"}",StandardCharsets.UTF_8);
        Files.writeString(out.resolve("sample.csv"),ExportFormats.csv(sample),StandardCharsets.UTF_8);
        try(OutputStream o=Files.newOutputStream(out.resolve("sample.docx"))){ExportFormats.docx(o,sample);}
        try(ZipFile z=new ZipFile(out.resolve("sample.docx").toFile())){
            check("DOCX content types",z.getEntry("[Content_Types].xml")!=null);
            check("DOCX relationships",z.getEntry("_rels/.rels")!=null);
            check("DOCX escaped Unicode text",new String(z.getInputStream(z.getEntry("word/document.xml")).readAllBytes(),StandardCharsets.UTF_8).contains("日本語 &amp; &lt;test&gt; 😀"));
        }
        int w=100,hh=100;int[] pixels=new int[w*hh];Arrays.fill(pixels,0xff303030);
        for(int y=20;y<80;y++)for(int x=15;x<85;x++)pixels[y*w+x]=0xffeeeeee;
        float[] quad=QuadDetector.detect(pixels,w,hh,1000,1000);
        check("Synthetic bright-page detection",quad!=null&&QuadDetector.valid(quad,1000,1000));
        check("Detected top left within expected bounds",quad[0]>=140&&quad[0]<=170&&quad[1]>=190&&quad[1]<=220);
        Arrays.fill(pixels,0xffb0b0b0);check("Low contrast returns no document",QuadDetector.detect(pixels,w,hh,1000,1000)==null);
        check("Reject crossed quadrilateral",!QuadDetector.valid(new float[]{0,0,100,100,100,0,0,100},100,100));
        check("Reject offscreen corners",!QuadDetector.valid(new float[]{-1,0,100,0,100,100,0,100},100,100));
        check("Accept convex document corners",QuadDetector.valid(new float[]{0,0,100,0,95,99,4,98},100,100));
        System.out.println("TOTAL: "+tests+" pure-JVM assertions passed");
    }
}
