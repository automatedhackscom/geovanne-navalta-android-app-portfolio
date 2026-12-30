package com.geo.camerarecorder;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** User-consented screen capture. One projection token / virtual display per session. */
public final class ScreenRecorderService extends Service {
    static final String START="com.geo.camerarecorder.SCREEN_START",STOP="com.geo.camerarecorder.SCREEN_STOP";
    static final String CHANNEL="screen_recording_v1";
    private static final int NOTIFICATION=72;
    static volatile RecorderService.Status status=new RecorderService.Status(false,false,"Ready",0,1f,null);
    private HandlerThread thread;private Handler worker;private Handler main;
    private MediaProjection projection;private VirtualDisplay display;private MediaRecorder recorder;

    private boolean running,finished,recording,audio;private int minutes;private PowerManager.WakeLock lock;
    private long started;private ProSettings pro;private Segments segments;private PlaybackAudio playback;private RecordingControls controls;private int audioMode;private boolean paused;private String audioWarning="";
    private void togglePause(){worker.post(()->{if(!recording||finished)return;if(playback!=null){main.post(()->android.widget.Toast.makeText(this,"Pause not available with internal audio",android.widget.Toast.LENGTH_SHORT).show());return;}try{if(paused)recorder.resume();else recorder.pause();paused=!paused;}catch(Exception e){android.util.Log.w("GeoCamera","Pause failed",e);}});}
    private final Runnable healthCheck=new Runnable(){public void run(){if(finished||!recording)return;String warning=Health.warning(ScreenRecorderService.this);if(pro.protect&&warning!=null){finish(warning+" · safe stop");return;}worker.postDelayed(this,5000);}};

    private final MediaProjection.Callback callback=new MediaProjection.Callback(){@Override public void onStop(){finish("Screen sharing ended");}};
    @Override public void onCreate(){
        super.onCreate();main=new Handler(Looper.getMainLooper());thread=new HandlerThread("GeoScreenRecord");thread.start();worker=new Handler(thread.getLooper());
        if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"Active screen recording",NotificationManager.IMPORTANCE_LOW);c.setDescription("Visible screen capture status and Stop action");getSystemService(NotificationManager.class).createNotificationChannel(c);}
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i==null){stopSelf();return START_NOT_STICKY;}
        if(STOP.equals(i.getAction())){if(running)worker.post(()->finish("Stopped"));else stopSelf();return START_NOT_STICKY;}
        if(!START.equals(i.getAction())||running||RecorderService.status.busy)return START_NOT_STICKY;
        running=true;pro=new ProSettings(this);audioMode=pro.screenAudio==0?(i.getBooleanExtra("audio",false)?2:1):pro.screenAudio;audio=audioMode==2;minutes=Math.max(1,Math.min(120,i.getIntExtra("minutes",30)));
        status=new RecorderService.Status(true,false,"Preparing screen recorder…",0,1f,null);
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            if(!nm.areNotificationsEnabled()||(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED))throw new SecurityException("Enable recording notifications");
            if(Build.VERSION.SDK_INT>=26&&nm.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)throw new SecurityException("Enable screen recording notification channel");
            if(audioMode>=2&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)throw new SecurityException("Microphone permission missing");
            if(audioMode>=3&&Build.VERSION.SDK_INT<29)throw new IllegalStateException("Internal audio requires Android 10 or later");
            if(pro.facecam&&(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED||!android.provider.Settings.canDrawOverlays(this)))throw new SecurityException("Facecam requires camera and overlay permissions");
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTIFICATION,notification("Preparing screen recording…"),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION|(audioMode==2||audioMode==4?ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE:0)|(pro.facecam?ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA:0));
            else startForeground(NOTIFICATION,notification("Preparing screen recording…"));
            worker.post(()->prepare(i));
        }catch(Exception e){status=new RecorderService.Status(false,false,"Screen recording: "+e.getMessage(),0,1f,null);finished=true;stopSelf();}
        return START_NOT_STICKY;
    }
    private Notification notification(String message){
        int f=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open=PendingIntent.getActivity(this,71,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),f);
        PendingIntent stop=PendingIntent.getService(this,72,new Intent(this,ScreenRecorderService.class).setAction(STOP),f);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_camera).setContentTitle("Geo Camera Recorder · Screen recording").setContentText(message).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_SERVICE).addAction(new Notification.Action.Builder(R.drawable.ic_camera,"STOP & SAVE",stop).build()).build();
    }
    private void prepare(Intent i){
        try{
            Intent consent=Build.VERSION.SDK_INT>=33?i.getParcelableExtra("consent",Intent.class):(Intent)i.getParcelableExtra("consent");
            if(consent==null||i.getIntExtra("result",Activity.RESULT_CANCELED)!=Activity.RESULT_OK)throw new SecurityException("Screen capture was not authorized");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,consent);
            if(projection==null)throw new SecurityException("Screen capture unavailable");
            projection.registerCallback(callback,worker);
            int[] dim=ScreenSize.fit(i.getIntExtra("width",720),i.getIntExtra("height",1280),pro.edge(i.getBooleanExtra("hd",false)));
            int fps=pro.fps;android.util.Size size=new android.util.Size(dim[0],dim[1]);if(!ProSettings.supports("video/avc",size,fps)&&!ProSettings.supports("video/hevc",size,fps)){fps=30;dim=ScreenSize.fit(i.getIntExtra("width",720),i.getIntExtra("height",1280),1280);size=new android.util.Size(dim[0],dim[1]);}int codec=pro.codec(size,fps);int bitrate=pro.bitrate(Math.max(dim[0],dim[1]),true);
            int density=Math.max(72,i.getIntExtra("density",320));
            lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"GeoCamera:ScreenRecording");lock.setReferenceCounted(false);lock.acquire((minutes+2L)*60_000);
            recorder=Build.VERSION.SDK_INT>=31?new MediaRecorder(this):new MediaRecorder();
            if(audio)recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(codec);recorder.setVideoSize(dim[0],dim[1]);recorder.setVideoFrameRate(fps);
            recorder.setVideoEncodingBitRate(bitrate);
            if(audio){recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);recorder.setAudioEncodingBitRate(pro.audioRate*1000);recorder.setAudioSamplingRate(44100);}
            recorder.setOnErrorListener((r,w,x)->worker.post(()->finish("Screen recorder error "+w+"/"+x)));
            recorder.setOnInfoListener((r,w,x)->worker.post(()->{if(!finished&&segments.info(r,w))finish("Recording limit reached");}));
            segments=new Segments(this,"ScreenRecordings","GeoScreen_",audioMode>=3?0:pro.segment,bitrate+(audio?pro.audioRate*1000:0));segments.start(recorder);recorder.prepare();
            if(audioMode>=3)try{playback=new PlaybackAudio(projection,getCacheDir(),pro,audioMode==4);}catch(Exception e){audioWarning=" · Internal audio unavailable: "+e.getMessage();}
            display=projection.createVirtualDisplay("GeoScreenRecording",dim[0],dim[1],density,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,recorder.getSurface(),null,worker);
            if(display==null)throw new IllegalStateException("Virtual display unavailable");
            recorder.start();recording=true;started=SystemClock.elapsedRealtime();if(playback!=null)try{playback.start(started);}catch(Exception e){audioWarning=" · Internal audio failed: "+e.getMessage();playback.file.delete();playback=null;}
            status=new RecorderService.Status(true,true,"Screen recording · "+dim[0]+"×"+dim[1],started,1f,null);
            main.post(()->{if(status.recording){getSystemService(NotificationManager.class).notify(NOTIFICATION,notification("Screen recording · Tap STOP & SAVE"));if(pro.facecam||pro.toolbar){controls=new RecordingControls(this,true,pro.facecam,i.getBooleanExtra("front",true),pro.faceSize,()->worker.post(()->finish("Stopped")),audioMode>=3?null:this::togglePause);controls.show();}}});worker.post(healthCheck);
            worker.postDelayed(()->finish("Recording time limit reached"),minutes*60_000L);
        }catch(Exception e){finish("Screen start failed: "+e.getMessage());}
    }
    private void finish(String reason){
        if(finished)return;finished=true;worker.removeCallbacks(healthCheck);main.post(()->{if(controls!=null)controls.close();});boolean valid=false;Uri saved=null;
        status=new RecorderService.Status(true,false,"Saving screen recording…",0,1f,null);
        if(recording&&recorder!=null){try{recorder.stop();valid=true;}catch(Exception e){reason+=" · video could not be finalized";}}recording=false;
        boolean audioOk=playback!=null&&playback.stop();
        if(display!=null){try{display.release();}catch(Exception ignored){}display=null;}
        if(projection!=null){try{projection.unregisterCallback(callback);projection.stop();}catch(Exception ignored){}projection=null;}
        if(recorder!=null){try{recorder.release();}catch(Exception ignored){}recorder=null;}
        if(segments!=null){saved=segments.finish(valid);valid=segments.count>0;reason+=segments.error+" · "+segments.count+" completed file(s)";}
        if(playback!=null){File merged=null;try{if(valid&&saved!=null&&audioOk){merged=File.createTempFile("geo_mux_",".mp4",getCacheDir());Remux.addAudio(this,saved,playback.file,merged,playback.offsetUs);Uri joined=GalleryFiles.publish(this,merged,"ScreenRecordings","GeoScreenAudio_");if(joined!=null){Uri original=saved;saved=joined;try{getContentResolver().delete(original,null,null);}catch(Exception ignored){}}}else audioWarning=" · Internal audio unavailable; video retained";}catch(Exception e){audioWarning=" · Audio merge failed; original video retained: "+e.getMessage();}finally{if(merged!=null)merged.delete();if(playback.thread==null||!playback.thread.isAlive())playback.file.delete();}}
        reason+=audioWarning;
        if(lock!=null&&lock.isHeld())lock.release();if(valid&&saved!=null)RecorderService.lastSaved=saved;
        final Uri result=saved;final String msg=reason+(valid?" · Screen MP4 saved":" · No completed video saved");
        main.post(()->{status=new RecorderService.Status(false,false,msg,0,1f,result);stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();});
    }
    @Override public void onDestroy(){if(worker!=null)worker.post(()->{if(!finished&&running)finish("Screen service stopped");worker.postDelayed(thread::quitSafely,1000);});super.onDestroy();}
}
