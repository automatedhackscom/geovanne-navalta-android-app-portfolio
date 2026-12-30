package com.geo.smarttextscanner;

import android.graphics.*;import android.graphics.pdf.PdfDocument;import android.text.*;
import java.io.*;import java.nio.charset.StandardCharsets;

final class AndroidExport {
    static final String[] TYPES={"TXT","PDF","DOCX","CSV","JSON","ZIP backup"};
    static final String[] MIME={"text/plain","application/pdf","application/vnd.openxmlformats-officedocument.wordprocessingml.document","text/csv","application/json","application/zip"};
    static final String[] EXT={"txt","pdf","docx","csv","json","zip"};
    static void write(OutputStream out,int type,String name,String text,SessionStore store)throws IOException{
        if(out==null)throw new IOException("Destination unavailable");
        switch(type){
            case 1:pdf(out,text);break;case 2:ExportFormats.docx(out,text);break;
            case 3:out.write(ExportFormats.csv(text).getBytes(StandardCharsets.UTF_8));break;
            case 4:out.write(("{\"session\":"+ExportFormats.json(name)+",\"text\":"+ExportFormats.json(text)+"}").getBytes(StandardCharsets.UTF_8));break;
            case 5:store.exportBackup(out);break;
            default:out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }
    private static void pdf(OutputStream out,String text)throws IOException{
        TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);p.setColor(Color.BLACK);p.setTextSize(12);
        StaticLayout layout=StaticLayout.Builder.obtain(text,0,text.length(),p,515).setIncludePad(false).setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY).build();
        PdfDocument pdf=new PdfDocument();try{
            int start=0,page=1,total=layout.getLineCount();
            do{int end=start;int top=total==0?0:layout.getLineTop(start);
                while(end<total&&layout.getLineBottom(end)-top<=752)end++;
                if(end==start&&start<total)end++;
                PdfDocument.Page pg=pdf.startPage(new PdfDocument.PageInfo.Builder(595,842,page++).create());
                Canvas c=pg.getCanvas();c.save();c.clipRect(40,45,555,797);c.translate(40,45-top);layout.draw(c);c.restore();pdf.finishPage(pg);start=end;
            }while(start<total);
            pdf.writeTo(out);
        }finally{pdf.close();}
    }
}
