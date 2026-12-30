package com.geo.remotecontrol;

import android.content.Context;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.*;
import java.util.function.Consumer;

/** Aspect-preserving remote image, local fit/fill/zoom and bounded single-finger input. */
final class RemoteCanvas extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF fit=new RectF();
    private final Handler main=new Handler(Looper.getMainLooper());
    private Bitmap frame;
    private ViewerClient viewer;
    private Consumer<String> feedback=message->{};
    private float x,y,zoom=1f,panX,panY,pinchDistance,pinchX,pinchY;
    private long down,lastFrame;
    private int downEpoch,pendingEpoch;
    private boolean inputEnabled,fill,tracking,multi;
    private Protocol.Gesture pendingTap;
    private long tapAt;
    private final Runnable sendTap=()->{
        Protocol.Gesture g=pendingTap;pendingTap=null;
        if(g!=null)send(g,false,pendingEpoch);
    };
    RemoteCanvas(Context c){super(c);setContentDescription("Live shared phone screen");setFocusable(true);}
    void attach(ViewerClient v){viewer=v;}
    void setFeedback(Consumer<String> value){feedback=value;}
    void enableInput(boolean value){inputEnabled=value;cancelTouches();}
    void setFill(boolean value){fill=value;resetZoom();}
    boolean isFill(){return fill;}
    void resetZoom(){zoom=1f;panX=panY=0;cancelTouches();updateMapping();invalidate();}
    void cancelTouches(){tracking=false;multi=false;pendingTap=null;main.removeCallbacks(sendTap);}
    void image(Bitmap b){
        // Only the UI thread owns the displayed bitmap.
        Bitmap previous=frame;frame=b;lastFrame=SystemClock.elapsedRealtime();
        if(previous!=null&&previous!=b){
            if(previous.getWidth()!=b.getWidth()||previous.getHeight()!=b.getHeight())resetZoom();
            // RenderThread may still reference the prior bitmap; GC releases it safely.
        }
        updateMapping();invalidate();
    }
    void hideFrame(){cancelTouches();frame=null;lastFrame=0;fit.setEmpty();invalidate();}
    void clear(){
        cancelTouches();inputEnabled=false;viewer=null;frame=null;fit.setEmpty();invalidate();
    }
    private void updateMapping(){
        if(frame==null){fit.setEmpty();return;}
        Viewport.Rect r=Viewport.map(getWidth(),getHeight(),frame.getWidth(),frame.getHeight(),fill,zoom,panX,panY);
        fit.set(r.left(),r.top(),r.left()+r.width(),r.top()+r.height());
        panX=fit.centerX()-getWidth()/2f;panY=fit.centerY()-getHeight()/2f;
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);resetZoom();}
    @Override protected void onDetachedFromWindow(){cancelTouches();super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.drawColor(0xff080d15);
        if(frame==null){paint.setColor(0xff8fa4b4);paint.setTextSize(14*getResources().getDisplayMetrics().scaledDensity);
            paint.setTextAlign(Paint.Align.CENTER);canvas.drawText("Waiting for the host screen…",getWidth()/2f,getHeight()/2f,paint);return;}
        updateMapping();canvas.drawBitmap(frame,null,fit,paint);
    }
    private float normX(float p){return (p-fit.left)/fit.width();}
    private float normY(float p){return (p-fit.top)/fit.height();}
    private float distance(MotionEvent e){return (float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));}
    private int readiness(){
        if(!inputEnabled||viewer==null)return Protocol.INPUT_PAUSED;
        if(fit.isEmpty()||SystemClock.elapsedRealtime()-lastFrame>=Protocol.FRAME_FRESH_MS)return Protocol.INPUT_STALE;
        return viewer.inputReadiness();
    }
    private void send(Protocol.Gesture gesture,boolean doubleTap,int epoch){
        int result=readiness();
        if(result==Protocol.INPUT_OK)result=viewer.gesture(gesture,doubleTap,epoch);
        feedback.accept(result==Protocol.INPUT_OK?"Sending input…":Protocol.inputMessage(result));
    }
    private void tap(Protocol.Gesture g,int epoch){
        long now=SystemClock.elapsedRealtime();
        if(pendingTap!=null){
            Protocol.Gesture previous=pendingTap;pendingTap=null;main.removeCallbacks(sendTap);
            if(epoch==pendingEpoch&&now-tapAt<=ViewConfiguration.getDoubleTapTimeout()&&Math.abs(previous.x1()-g.x1())+Math.abs(previous.y1()-g.y1())<0.04f){
                send(g,true,epoch);return;
            }
            // One in-flight action only; don't queue a second unrelated tap.
            send(previous,false,pendingEpoch);return;
        }
        pendingTap=g;pendingEpoch=epoch;tapAt=now;main.postDelayed(sendTap,ViewConfiguration.getDoubleTapTimeout());
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(frame==null||fit.isEmpty())return false;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                multi=false;tracking=fit.contains(e.getX(),e.getY());
                if(tracking){x=normX(e.getX());y=normY(e.getY());down=SystemClock.elapsedRealtime();downEpoch=viewer==null?0:viewer.currentEpoch();}
                if(!tracking&&inputEnabled)feedback.accept("Tap inside the remote image.");
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                // Multifinger gestures are local zoom/pan only, never sent to host.
                cancelTouches();multi=true;
                if(e.getPointerCount()>=2){pinchDistance=distance(e);pinchX=(e.getX(0)+e.getX(1))/2;pinchY=(e.getY(0)+e.getY(1))/2;}
                return true;
            case MotionEvent.ACTION_MOVE:
                if(multi&&e.getPointerCount()>=2){
                    float d=distance(e),cx=(e.getX(0)+e.getX(1))/2,cy=(e.getY(0)+e.getY(1))/2;
                    if(pinchDistance>0&&d>0){
                        float anchorX=normX(pinchX),anchorY=normY(pinchY);
                        zoom=Math.max(1f,Math.min(4f,zoom*d/pinchDistance));
                        updateMapping();
                        panX+=cx-(fit.left+anchorX*fit.width());panY+=cy-(fit.top+anchorY*fit.height());
                        updateMapping();invalidate();
                    }
                    pinchDistance=d;pinchX=cx;pinchY=cy;return true;
                }
                return true;
            case MotionEvent.ACTION_POINTER_UP:tracking=false;multi=true;return true;
            case MotionEvent.ACTION_CANCEL:cancelTouches();return true;
            case MotionEvent.ACTION_UP:
                if(multi){multi=false;tracking=false;return true;}
                if(!tracking)return true;tracking=false;
                if(!inputEnabled)return true;
                float endX=normX(e.getX()),endY=normY(e.getY());
                long elapsed=SystemClock.elapsedRealtime()-down;
                boolean isTap=Math.abs(endX-x)+Math.abs(endY-y)<0.025f;
                if(isTap){endX=x;endY=y;performClick();}
                int duration=isTap?(elapsed>=500?(int)Math.min(1000,elapsed):70):(int)Math.max(100,Math.min(1000,elapsed));
                Protocol.Gesture gesture=new Protocol.Gesture(x,y,endX,endY,duration);
                if(!fit.contains(e.getX(),e.getY())||!gesture.valid()){
                    feedback.accept(Protocol.inputMessage(Protocol.INPUT_INVALID));return true;
                }
                if(readiness()!=Protocol.INPUT_OK){feedback.accept(Protocol.inputMessage(readiness()));return true;}
                if(viewer==null||downEpoch!=viewer.currentEpoch()){feedback.accept(Protocol.inputMessage(Protocol.INPUT_SCOPE));return true;}
                if(isTap&&duration==70)tap(gesture,downEpoch);else{
                    pendingTap=null;main.removeCallbacks(sendTap);send(gesture,false,downEpoch);
                }
                return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
