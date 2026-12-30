package com.geo.remotecontrol;

/** Pure coordinate mapping shared by the Android surface and JVM tests. */
final class Viewport {
    record Rect(float left,float top,float width,float height){
        boolean contains(float x,float y){return width>0&&height>0&&x>=left&&x<left+width&&y>=top&&y<top+height;}
        float x(float x){return (x-left)/width;}
        float y(float y){return (y-top)/height;}
    }
    private static float clamp(float x,float low,float high){return Math.max(low,Math.min(high,x));}
    static Rect map(int viewW,int viewH,int imageW,int imageH,boolean fill,float zoom,float panX,float panY){
        if(viewW<=0||viewH<=0||imageW<=0||imageH<=0||!Float.isFinite(zoom)||!Float.isFinite(panX)||!Float.isFinite(panY))
            return new Rect(0,0,0,0);
        float scale=fill?Math.max(viewW/(float)imageW,viewH/(float)imageH):Math.min(viewW/(float)imageW,viewH/(float)imageH);
        scale*=clamp(zoom,1f,4f);
        float w=imageW*scale,h=imageH*scale;
        float maxX=Math.max(0,(w-viewW)/2),maxY=Math.max(0,(h-viewH)/2);
        return new Rect((viewW-w)/2+clamp(panX,-maxX,maxX),(viewH-h)/2+clamp(panY,-maxY,maxY),w,h);
    }
}
