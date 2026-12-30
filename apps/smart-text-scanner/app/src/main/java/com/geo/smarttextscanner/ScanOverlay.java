package com.geo.smarttextscanner;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.util.AttributeSet;
import java.util.*;

public final class ScanOverlay extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<RectF> boxes=Collections.emptyList();
    private float[] page;
    private RectF roi;
    public ScanOverlay(Context c,AttributeSet a){super(c,a);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void update(List<RectF> b,float[] q){boxes=b;page=q;invalidate();}
    RectF selection(){return roi==null?null:new RectF(roi);}
    void setSelection(RectF r){roi=r;invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*getResources().getDisplayMetrics().density);p.setColor(0xff52e8ac);
        for(RectF b:boxes)c.drawRoundRect(b,4,4,p);
        if(page!=null){Path path=new Path();path.moveTo(page[0],page[1]);for(int i=2;i<8;i+=2)path.lineTo(page[i],page[i+1]);path.close();p.setColor(0xfffdd65c);c.drawPath(path,p);}
        if(roi!=null){p.setStyle(Paint.Style.FILL);p.setColor(0x99000000);c.drawRect(0,0,getWidth(),roi.top,p);c.drawRect(0,roi.bottom,getWidth(),getHeight(),p);c.drawRect(0,roi.top,roi.left,roi.bottom,p);c.drawRect(roi.right,roi.top,getWidth(),roi.bottom,p);p.setStyle(Paint.Style.STROKE);p.setColor(0xff74c8ff);c.drawRect(roi,p);}
    }
}
