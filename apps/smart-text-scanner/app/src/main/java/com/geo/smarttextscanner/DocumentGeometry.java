package com.geo.smarttextscanner;

import android.graphics.*;
import android.media.Image;
import androidx.camera.core.ImageProxy;
import java.io.*;
import android.content.ContentResolver;
import android.net.Uri;
import androidx.exifinterface.media.ExifInterface;

/** Bright-page detection: bounded sampling, contrast/convexity checks; no guess is forced. */
final class DocumentGeometry {
    static final int MAX_SIDE=2200;
    static Bitmap rotate(Bitmap b,int degrees,boolean flipX,boolean flipY){
        if(degrees==0&&!flipX&&!flipY)return b;
        Matrix m=new Matrix();m.postScale(flipX?-1:1,flipY?-1:1);m.postRotate(degrees);
        Bitmap result=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
        if(result!=b)b.recycle();return result;
    }
    static Bitmap load(ContentResolver resolver,Uri uri)throws IOException{
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream in=resolver.openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
        if(o.outWidth<=0||o.outHeight<=0)throw new IOException("Unsupported image");
        o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>MAX_SIDE*1.5)o.inSampleSize*=2;
        o.inJustDecodeBounds=false;o.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap b;try(InputStream in=resolver.openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,o);}
        if(b==null)throw new IOException("Unable to decode image");
        int orientation=1;try(InputStream in=resolver.openInputStream(uri)){orientation=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);}catch(IOException ignored){}
        switch(orientation){
            case 2:b=rotate(b,0,true,false);break;case 3:b=rotate(b,180,false,false);break;
            case 4:b=rotate(b,0,false,true);break;case 5:b=rotate(b,270,true,false);break;
            case 6:b=rotate(b,90,false,false);break;case 7:b=rotate(b,90,true,false);break;
            case 8:b=rotate(b,270,false,false);break;
        }
        return b;
    }
    /** Returns TL,TR,BR,BL in the original bitmap coordinate space. */
    static float[] detect(Bitmap b){
        int w=b.getWidth(),h=b.getHeight(),sw=Math.max(1,Math.min(160,w)),sh=Math.max(1,Math.min(160,h));
        Bitmap small=Bitmap.createScaledBitmap(b,sw,sh,true);int[] p=new int[sw*sh];small.getPixels(p,0,sw,0,0,sw,sh);
        if(small!=b)small.recycle();
        return QuadDetector.detect(p,sw,sh,w,h);
    }
    static boolean valid(float[] q,int w,int h){return QuadDetector.valid(q,w,h);}
    static float[] full(Bitmap b){return new float[]{0,0,b.getWidth()-1,0,b.getWidth()-1,b.getHeight()-1,0,b.getHeight()-1};}
    static final class Warped { final Bitmap bitmap;final Matrix sourceFromResult;Warped(Bitmap b,Matrix m){bitmap=b;sourceFromResult=m;} }
    static Warped warp(Bitmap src,float[] q){
        Matrix m=new Matrix(),inverse=new Matrix();
        if(!valid(q,src.getWidth(),src.getHeight()))return new Warped(src,inverse);
        int w=Math.max(32,Math.min(MAX_SIDE,(int)Math.max(distance(q,0,2),distance(q,4,6))));
        int h=Math.max(32,Math.min(MAX_SIDE,(int)Math.max(distance(q,0,6),distance(q,2,4))));
        float[] target={0,0,w,0,w,h,0,h};
        if(!m.setPolyToPoly(q,0,target,0,4)||!m.invert(inverse))return new Warped(src,new Matrix());
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawColor(Color.WHITE);c.drawBitmap(src,m,new Paint(Paint.FILTER_BITMAP_FLAG));return new Warped(out,inverse);
    }
    private static double distance(float[] q,int i,int j){return Math.hypot(q[i]-q[j],q[i+1]-q[j+1]);}
}
