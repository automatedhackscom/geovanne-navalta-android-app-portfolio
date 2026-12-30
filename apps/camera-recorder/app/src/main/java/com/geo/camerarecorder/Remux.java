package com.geo.camerarecorder;
import android.content.Context;import android.media.*;import android.net.Uri;import java.io.*;import java.nio.*;
final class Remux {
    static void addAudio(Context c,Uri video,File audio,File output,long offsetUs)throws Exception{
        MediaExtractor v=new MediaExtractor(),a=new MediaExtractor();MediaMuxer mux=null;boolean started=false;try{v.setDataSource(c,video,null);a.setDataSource(audio.getPath());int vi=find(v,"video/"),ai=find(a,"audio/");if(vi<0||ai<0)throw new IOException("Video/audio track missing");MediaFormat vf=v.getTrackFormat(vi);mux=new MediaMuxer(output.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);if(vf.containsKey(MediaFormat.KEY_ROTATION))mux.setOrientationHint(vf.getInteger(MediaFormat.KEY_ROTATION));int vt=mux.addTrack(vf),at=mux.addTrack(a.getTrackFormat(ai));mux.start();started=true;v.selectTrack(vi);a.selectTrack(ai);long duration=vf.containsKey(MediaFormat.KEY_DURATION)?vf.getLong(MediaFormat.KEY_DURATION):Long.MAX_VALUE;copy(v,mux,vt,0,Long.MAX_VALUE);copy(a,mux,at,offsetUs,duration);mux.stop();started=false;
        }finally{v.release();a.release();if(mux!=null){if(started)try{mux.stop();}catch(Exception ignored){}mux.release();}}
    }
    static int find(MediaExtractor e,String prefix){for(int i=0;i<e.getTrackCount();i++){String s=e.getTrackFormat(i).getString(MediaFormat.KEY_MIME);if(s!=null&&s.startsWith(prefix))return i;}return -1;}
    static void copy(MediaExtractor e,MediaMuxer m,int track,long offset,long max)throws Exception{ByteBuffer b=ByteBuffer.allocateDirect(16*1024*1024);MediaCodec.BufferInfo i=new MediaCodec.BufferInfo();while(e.getSampleTime()>=0){long t=e.getSampleTime()+offset;if(t>=max)break;b.clear();int n=e.readSampleData(b,0);if(n<0)break;i.set(0,n,t,(e.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0);m.writeSampleData(track,b,i);e.advance();}}
}
