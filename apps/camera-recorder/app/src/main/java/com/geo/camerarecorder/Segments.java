package com.geo.camerarecorder;
import android.content.*;import android.media.*;import android.net.Uri;import android.os.*;import android.provider.MediaStore;import java.io.*;
/** Each rollover closes and publishes the previous output. Android 8+ size-based rollover. */
final class Segments {
    final Context c;final String sub,prefix;final int minutes;final long limit;Entry current,next;Uri last;int count;String error="";
    Segments(Context c,String sub,String prefix,int minutes,int bits){this.c=c;this.sub=sub;this.prefix=prefix;this.minutes=Build.VERSION.SDK_INT>=26?minutes:0;limit=Math.max(1_000_000L,(long)bits*60*Math.max(1,minutes)/8);}
    final class Entry {Uri uri;File file;ParcelFileDescriptor fd;
        Entry()throws Exception{String n=GalleryFiles.name(prefix);if(Build.VERSION.SDK_INT>=29){ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.DISPLAY_NAME,n);v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");v.put(MediaStore.Video.Media.RELATIVE_PATH,GalleryFiles.folder(sub));v.put(MediaStore.Video.Media.IS_PENDING,1);uri=c.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("Gallery entry unavailable");try{fd=c.getContentResolver().openFileDescriptor(uri,"rw");if(fd==null)throw new IOException("Gallery file unavailable");}catch(Exception e){c.getContentResolver().delete(uri,null,null);throw e;}}else{File dir=new File(Environment.getExternalStorageDirectory(),GalleryFiles.folder(sub));if(!dir.exists()&&!dir.mkdirs())throw new IOException("Movies folder unavailable");file=new File(dir,n);}}
        void first(MediaRecorder r){if(fd!=null)r.setOutputFile(fd.getFileDescriptor());else r.setOutputFile(file.getPath());}
        void following(MediaRecorder r)throws IOException{if(fd!=null)r.setNextOutputFile(fd.getFileDescriptor());else r.setNextOutputFile(file);}
        void close(boolean valid){try{if(fd!=null){fd.close();fd=null;}if(uri!=null){if(valid){ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.IS_PENDING,0);if(c.getContentResolver().update(uri,v,null,null)<=0)throw new IOException("Publish failed");last=uri;count++;}else c.getContentResolver().delete(uri,null,null);}else if(file!=null){if(valid){MediaScannerConnection.scanFile(c,new String[]{file.getPath()},new String[]{"video/mp4"},null);count++;}else file.delete();}}catch(Exception e){error=" · Gallery error: "+e.getMessage();}}
    }
    void start(MediaRecorder r)throws Exception{current=new Entry();current.first(r);if(minutes>0)r.setMaxFileSize(limit);}
    /** Return true for an unhandled hard limit, which should stop recording. */
    boolean info(MediaRecorder r,int what){if(Build.VERSION.SDK_INT>=26&&minutes>0){if(what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING){if(next==null)try{next=new Entry();next.following(r);}catch(Exception e){if(next!=null)next.close(false);next=null;error=" · Rollover failed: "+e.getMessage();}return false;}if(what==MediaRecorder.MEDIA_RECORDER_INFO_NEXT_OUTPUT_FILE_STARTED&&next!=null){current.close(true);current=next;next=null;return false;}}return what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED||what==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED;}
    Uri finish(boolean valid){if(current!=null){current.close(valid);current=null;}if(next!=null){next.close(false);next=null;}return last;}
}
