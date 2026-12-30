package com.geo.remotecontrol;

import android.content.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.io.*;
import java.util.*;

final class PairingQr {
    private static final int SIZE=720;
    private PairingQr(){}
    static Bitmap bitmap(String invitation)throws WriterException{
        Protocol.Pairing.parse(invitation);
        Map<EncodeHintType,Object> options=new EnumMap<>(EncodeHintType.class);
        options.put(EncodeHintType.MARGIN,4);
        options.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);
        BitMatrix bits=new QRCodeWriter().encode(invitation,BarcodeFormat.QR_CODE,SIZE,SIZE,options);
        int[] pixels=new int[SIZE*SIZE];
        for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++)pixels[y*SIZE+x]=bits.get(x,y)?0xff000000:0xffffffff;
        return Bitmap.createBitmap(pixels,SIZE,SIZE,Bitmap.Config.ARGB_8888);
    }
    static String decodeImage(ContentResolver resolver,Uri uri)throws Exception{
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("Invalid image URI");
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        try(InputStream stream=resolver.openInputStream(uri)){
            if(stream==null)throw new IOException("Image unavailable");
            BitmapFactory.decodeStream(stream,null,opts);
        }
        if(opts.outWidth<1||opts.outHeight<1||opts.outWidth>16384||opts.outHeight>16384)
            throw new IOException("Unsupported image dimensions");
        int sample=1;while(Math.max(opts.outWidth,opts.outHeight)/sample>2048)sample*=2;
        BitmapFactory.Options decode=new BitmapFactory.Options();decode.inSampleSize=sample;decode.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap image;
        try(InputStream stream=resolver.openInputStream(uri)){
            if(stream==null)throw new IOException("Image unavailable");
            image=BitmapFactory.decodeStream(stream,null,decode);
        }
        if(image==null)throw new IOException("Invalid image");
        try{
            int w=image.getWidth(),h=image.getHeight();
            if(w<1||h<1||(long)w*h>4_500_000)throw new IOException("Image too large");
            int[] pixels=new int[w*h];image.getPixels(pixels,0,w,0,0,w,h);
            BinaryBitmap binary=new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,pixels)));
            Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
            hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
            String text=new QRCodeReader().decode(binary,hints).getText();
            return Protocol.Pairing.parse(text).encode();
        }finally{image.recycle();}
    }
    static File createShare(Context ctx,Bitmap bitmap)throws IOException{
        File dir=new File(ctx.getCacheDir(),"pairing-qr");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("QR cache unavailable");
        purgeExpired(ctx);
        File f=new File(dir,"qr-"+UUID.randomUUID()+".png");
        try(OutputStream out=new FileOutputStream(f)){
            if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("QR image unavailable");
        }catch(IOException|RuntimeException e){f.delete();throw e;}
        return f;
    }
    static void purgeExpired(Context ctx){
        File dir=new File(ctx.getCacheDir(),"pairing-qr");File[] files=dir.listFiles();if(files==null)return;
        long now=System.currentTimeMillis();
        for(File file:files)if(file.isFile()&&(!file.getName().startsWith("qr-")||now-file.lastModified()>=Protocol.INVITATION_MS||now<file.lastModified()))file.delete();
    }
    static void purgeAll(Context ctx){
        File[] files=new File(ctx.getCacheDir(),"pairing-qr").listFiles();
        if(files!=null)for(File file:files)if(file.isFile())file.delete();
    }
}
