package com.geo.smarttextscanner;
import android.content.Context;import android.graphics.*;import android.view.*;
/** Draggable four-corner preview for a single imported image. */
final class CornerView extends View {
    private final Bitmap bitmap;private final float[] q;private final Paint p=new Paint(3);private final RectF image=new RectF();private int active=-1;
    CornerView(Context c,Bitmap b,float[] corners){super(c);bitmap=b;q=corners==null?DocumentGeometry.full(b):corners.clone();setContentDescription("Drag the four page corners");}
    float[] corners(){return q.clone();}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int desired=(int)(320*getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(getSuggestedMinimumWidth()+desired,widthSpec),resolveSize(desired,heightSpec));
    }
    @Override protected void onDraw(Canvas c){float scale=Math.min(getWidth()/(float)bitmap.getWidth(),getHeight()/(float)bitmap.getHeight());float w=bitmap.getWidth()*scale,h=bitmap.getHeight()*scale;image.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);p.setColor(Color.WHITE);p.setStyle(Paint.Style.FILL);c.drawBitmap(bitmap,null,image,p);Path path=new Path();for(int i=0;i<4;i++){float x=image.left+q[2*i]*scale,y=image.top+q[2*i+1]*scale;if(i==0)path.moveTo(x,y);else path.lineTo(x,y);p.setColor(0xff52e8ac);c.drawCircle(x,y,13,p);}path.close();p.setStrokeWidth(4);p.setStyle(Paint.Style.STROKE);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);}
    @Override public boolean onTouchEvent(android.view.MotionEvent e){float scale=image.width()/bitmap.getWidth();if(scale<=0)return false;
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){float best=Float.MAX_VALUE;for(int i=0;i<4;i++){float d=(float)Math.hypot(e.getX()-image.left-q[2*i]*scale,e.getY()-image.top-q[2*i+1]*scale);if(d<best){best=d;active=i;}}return true;}
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&active>=0){q[2*active]=Math.max(0,Math.min(bitmap.getWidth()-1,(e.getX()-image.left)/scale));q[2*active+1]=Math.max(0,Math.min(bitmap.getHeight()-1,(e.getY()-image.top)/scale));invalidate();return true;}
        if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){active=-1;performClick();return true;}return true;}
    @Override public boolean performClick(){super.performClick();return true;}
}
