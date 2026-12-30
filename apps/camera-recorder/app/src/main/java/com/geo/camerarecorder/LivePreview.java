package com.geo.camerarecorder;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.media.Image;
import android.util.Size;
import java.nio.ByteBuffer;

/** Low-resolution in-memory viewfinder. No extra camera or video file. */
final class LivePreview {
    static Size choose(Size[] sizes) {
        if(sizes==null || sizes.length==0)throw new IllegalStateException("No YUV preview stream");
        Size best=null; long score=Long.MAX_VALUE;
        for(Size s:sizes){
            if(s.getWidth()>1280||s.getHeight()>720)continue;
            long area=(long)s.getWidth()*s.getHeight();
            long delta=Math.abs(area-640L*360)+(long)(Math.abs(s.getWidth()/(double)s.getHeight()-16.0/9)*100000);
            if(delta<score){score=delta;best=s;}
        }
        if(best==null)throw new IllegalStateException("No small preview stream");
        return best;
    }
    static Bitmap bitmap(Image im,int rotation,boolean mirror) {
        android.graphics.Rect crop=im.getCropRect();int sw=crop.width(),sh=crop.height();
        int step=Math.max(1,(Math.max(sw,sh)+479)/480),w=Math.max(1,sw/step),h=Math.max(1,sh/step);
        Image.Plane[] planes=im.getPlanes(); ByteBuffer y=planes[0].getBuffer().slice(),u=planes[1].getBuffer().slice(),v=planes[2].getBuffer().slice();
        int[] pixels=new int[w*h];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++){
            int sx=crop.left+i*step,sy=crop.top+j*step;
            int yy=(y.get(sy*planes[0].getRowStride()+sx*planes[0].getPixelStride())&255)-16;
            int uu=(u.get((sy/2)*planes[1].getRowStride()+(sx/2)*planes[1].getPixelStride())&255)-128;
            int vv=(v.get((sy/2)*planes[2].getRowStride()+(sx/2)*planes[2].getPixelStride())&255)-128;
            int l=298*Math.max(0,yy);
            pixels[j*w+i]=0xff000000|(clamp((l+409*vv+128)>>8)<<16)|(clamp((l-100*uu-208*vv+128)>>8)<<8)|clamp((l+516*uu+128)>>8);
        }
        Bitmap raw=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);Matrix m=new Matrix();m.postRotate(rotation);if(mirror)m.postScale(-1f,1f);
        Bitmap result=Bitmap.createBitmap(raw,0,0,w,h,m,true);if(result!=raw)raw.recycle();return result;
    }
    private static int clamp(int x){return Math.max(0,Math.min(255,x));}
}
