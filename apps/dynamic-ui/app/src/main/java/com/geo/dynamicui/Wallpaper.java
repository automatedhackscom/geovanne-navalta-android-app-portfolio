package com.geo.dynamicui;
import android.service.wallpaper.WallpaperService; import android.graphics.*; import android.os.*; import android.view.*;
public class Wallpaper extends WallpaperService {
 public Engine onCreateEngine(){return new Art();}
 class Art extends Engine { final Handler h=new Handler(Looper.getMainLooper()); final Paint p=new Paint(3); boolean visible; final Runnable tick=this::draw;
 public void onVisibilityChanged(boolean v){visible=v;h.removeCallbacks(tick);if(v)draw();} public void onSurfaceChanged(SurfaceHolder s,int f,int w,int y){if(visible)draw();} public void onSurfaceDestroyed(SurfaceHolder s){visible=false;h.removeCallbacks(tick);super.onSurfaceDestroyed(s);} public void onDestroy(){visible=false;h.removeCallbacks(tick);super.onDestroy();}
 void draw(){h.removeCallbacks(tick);if(!visible)return;Canvas c=null;try{c=getSurfaceHolder().lockCanvas();if(c!=null){float w=c.getWidth(),z=c.getHeight();double t=SystemClock.elapsedRealtime()/1000.0;int mode=(int)(t/30)%3;c.drawColor(0xff080e20);for(int i=0;i<7;i++){float x=(float)(w*(.5+.42*Math.sin(t*.15+i*2))),y=(float)(z*(.5+.4*Math.cos(t*.12+i)));float r=w*(.3f+i*.04f);int color=Color.HSVToColor(130,new float[]{(float)((t*2+i*45+mode*90)%360),.8f,1});p.setShader(new RadialGradient(x,y,r,color,Color.TRANSPARENT,Shader.TileMode.CLAMP));c.drawCircle(x,y,r,p);}p.setShader(null);p.setColor(0x99ffffff);for(int i=0;i<40;i++){float x=(float)((i*137.51+t*(mode+1)*8)%w),y=(float)((i*193.7+t*5)%z);c.drawCircle(x,y,1+i%3,p);}}}catch(RuntimeException ignored){}finally{if(c!=null)getSurfaceHolder().unlockCanvasAndPost(c);if(visible)h.postDelayed(tick,66);}}
 }
}
