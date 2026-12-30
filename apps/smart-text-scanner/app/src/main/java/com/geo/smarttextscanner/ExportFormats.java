package com.geo.smarttextscanner;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

/** Text-only portable file formats, with no office runtime dependency. */
public final class ExportFormats {
    private ExportFormats(){}
    public static String json(String s) {
        StringBuilder b=new StringBuilder("\"");
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            switch(c){
                case '"': b.append("\\\"");break;
                case '\\':b.append("\\\\");break;
                case '\n':b.append("\\n");break;
                case '\r':b.append("\\r");break;
                case '\t':b.append("\\t");break;
                default:if(c<32)b.append(String.format(java.util.Locale.ROOT,"\\u%04x",(int)c));else b.append(c);
            }
        }
        return b.append('"').toString();
    }
    public static String csv(String text) {
        StringBuilder b=new StringBuilder("line,text\r\n");int i=1;
        for(String line:ScanLogic.lines(text)) {
            // Defuse spreadsheet formula execution on opening exported OCR text.
            if(line.matches("(?s)^\\s*[=+@-].*"))line="'"+line;
            b.append(i++).append(",\"").append(line.replace("\"","\"\"")).append("\"\r\n");
        }
        return b.toString();
    }
    static String xml(String s) {
        StringBuilder b=new StringBuilder();
        s.codePoints().forEach(c->{
            if(c==38)b.append("&amp;");else if(c==60)b.append("&lt;");else if(c==62)b.append("&gt;");
            else if(c==9||c==10||c==13||(c>=32&&c<=0xD7FF)||(c>=0xE000&&c<=0xFFFD)||(c>=0x10000&&c<=0x10FFFF))b.appendCodePoint(c);
        });return b.toString();
    }
    private static void entry(ZipOutputStream z,String name,String s)throws IOException{
        z.putNextEntry(new ZipEntry(name));z.write(s.getBytes(StandardCharsets.UTF_8));z.closeEntry();
    }
    public static void docx(OutputStream out,String text)throws IOException{
        try(ZipOutputStream z=new ZipOutputStream(out)){
            entry(z,"[Content_Types].xml","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>");
            entry(z,"_rels/.rels","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>");
            StringBuilder b=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>");
            for(String line:ScanLogic.lines(text))b.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(xml(line)).append("</w:t></w:r></w:p>");
            entry(z,"word/document.xml",b.append("<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:right=\"1440\"/></w:sectPr></w:body></w:document>").toString());
        }
    }
}
