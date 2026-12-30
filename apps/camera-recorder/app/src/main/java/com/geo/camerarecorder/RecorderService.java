package com.geo.camerarecorder;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.*;
import android.media.MediaRecorder;
import android.media.ImageReader;
import android.graphics.Bitmap;
import android.graphics.ImageFormat;
import android.view.Surface;
import java.util.ArrayList;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

public final class RecorderService extends Service {
    public static final String START="com.geo.camerarecorder.START", STOP="com.geo.camerarecorder.STOP";
    private static final String CHANNEL="recording_v1";
    private static final int NOTIFICATION=71;
    public static volatile Status status=new Status(false,false,"Ready",0,1f,null);
    public static final class Status {
        public final boolean busy, recording; public final String message; public final long started;
        public final float zoom; public final Uri saved;
        Status(boolean busy,boolean recording,String message,long started,float zoom,Uri saved) {
            this.busy=busy;this.recording=recording;this.message=message;this.started=started;this.zoom=zoom;this.saved=saved;
        }
    }
    // The recording service owns the preview stream; Activity never opens a second camera.
    public static volatile boolean previewRequested;
    public static volatile boolean previewSupported;
    public static volatile Bitmap previewFrame;
    public static volatile Uri lastSaved;
    private ImageReader previewReader;
    private long lastPreviewFrame;
    private HandlerThread thread; private Handler worker; private Handler main;
    private CameraDevice camera; private CameraCaptureSession session; private CaptureRequest.Builder request;
    private CameraCharacteristics characteristics; private MediaRecorder recorder;
    private PowerManager.WakeLock lock;
    private boolean finished, recording, audio, auto, hd, front, running; private int rotation, minutes;
    private long started, interval; private float maxZoom, currentZoom=1;
    private String format="";
    private ProSettings pro;private Segments segments;private RecordingControls controls;private boolean paused;private long pausedAt,pausedTotal,lastHealth;private int selectedFps;private float[][] customKeys;
    private static volatile boolean snapshotRequested;
    static void snapshot(Context c){if(!status.recording||!previewSupported){android.widget.Toast.makeText(c,"Snapshot requires a supported camera preview stream.",android.widget.Toast.LENGTH_LONG).show();return;}snapshotRequested=true;}
    private static volatile Float manualOverride;private static volatile float[] focusPoint;
    static void setManualZoom(float v){manualOverride=Math.max(1,Math.min(10,v));}
    static void resumeAutoZoom(){manualOverride=null;}
    static void focus(float x,float y){focusPoint=new float[]{x,y};}
    private void togglePause(){worker.post(()->{if(!recording||finished)return;try{if(paused){recorder.resume();pausedTotal+=SystemClock.elapsedRealtime()-pausedAt;}else{recorder.pause();pausedAt=SystemClock.elapsedRealtime();}paused=!paused;}catch(Exception e){android.util.Log.w("GeoCamera","Pause failed",e);}});}

    @Override public void onCreate(){
        super.onCreate(); main=new Handler(Looper.getMainLooper()); thread=new HandlerThread("GeoCameraRecord");thread.start();worker=new Handler(thread.getLooper());
        if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"Active camera recording",NotificationManager.IMPORTANCE_LOW);c.setDescription("Shows when video is being recorded, with a Stop action");getSystemService(NotificationManager.class).createNotificationChannel(c);}
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null){stopSelf();return START_NOT_STICKY;}
        if(STOP.equals(intent.getAction())){if(running) worker.post(()->finish("Stopped"));else stopSelf();return START_NOT_STICKY;}
        if(!START.equals(intent.getAction()) || running || ScreenRecorderService.status.busy) return START_NOT_STICKY;
        running=true;pro=new ProSettings(this);customKeys=null;if(pro.pattern==4)try{customKeys=ZoomMath.parseKeyframes(pro.keyframes);}catch(Exception ignored){}manualOverride=null;focusPoint=null;
        previewRequested=false;previewSupported=false;previewFrame=null;snapshotRequested=false;
        audio=intent.getBooleanExtra("audio",false);auto=intent.getBooleanExtra("auto",true);hd=intent.getBooleanExtra("hd",false);front=intent.getBooleanExtra("front",false);
        rotation=intent.getIntExtra("rotation",0); minutes=Math.max(1,Math.min(120,intent.getIntExtra("minutes",30)));
        interval=1000L*Math.max(2,Math.min(120,intent.getIntExtra("interval",10))); maxZoom=intent.getFloatExtra("zoom",2f);
        status=new Status(true,false,"Preparing camera…",0,1f,null);
        try {
            if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED || (audio && checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)) throw new SecurityException("Camera/microphone permission missing");
            if(!getSystemService(NotificationManager.class).areNotificationsEnabled() || (Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)) throw new SecurityException("Enable recording notifications first");
            if(Build.VERSION.SDK_INT>=26 && getSystemService(NotificationManager.class).getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE) throw new SecurityException("Enable the recording notification channel");
            if(Build.VERSION.SDK_INT>=29) startForeground(NOTIFICATION,notification("Preparing camera…"),ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA | (audio?ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE:0));
            else startForeground(NOTIFICATION,notification("Preparing camera…"));
        }catch(Exception e){status=new Status(false,false,"Cannot start: "+e.getMessage(),0,1f,null);finished=true;stopSelf();return START_NOT_STICKY;}
        worker.post(this::prepare); return START_NOT_STICKY;
    }
    private Notification notification(String message){
        int f=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),f);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,RecorderService.class).setAction(STOP),f);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_camera).setContentTitle("Geo Camera Recorder · Camera active").setContentText(message).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_SERVICE).addAction(new Notification.Action.Builder(R.drawable.ic_camera,"STOP & SAVE",stop).build()).build();
    }
    private void prepare(){
        try {
            lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"GeoCamera:Recording");lock.setReferenceCounted(false);lock.acquire((minutes+2L)*60_000);
            CameraManager cm=getSystemService(CameraManager.class); String cameraId=CameraUtil.select(cm,front);
            characteristics=cm.getCameraCharacteristics(cameraId); int fps=CameraUtil.fps(characteristics);android.util.Range<Integer>[] ranges=characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);if(ranges!=null)for(android.util.Range<Integer> r:ranges)if(r.contains(pro.fps)){fps=pro.fps;break;} Size size=CameraUtil.videoSize(characteristics,pro.edge(hd),fps);if(!ProSettings.supports("video/avc",size,fps)&&!ProSettings.supports("video/hevc",size,fps))fps=CameraUtil.fps(characteristics);selectedFps=fps;int bitrate=pro.bitrate(size.getWidth(),false);int codec=pro.codec(size,fps);
            maxZoom=ZoomMath.clamp(maxZoom,CameraUtil.maxZoom(characteristics));
            recorder=Build.VERSION.SDK_INT>=31?new MediaRecorder(this):new MediaRecorder();
            if(audio) recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(codec);recorder.setVideoSize(size.getWidth(),size.getHeight());recorder.setVideoFrameRate(fps);
            recorder.setVideoEncodingBitRate(bitrate);
            if(audio){recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);recorder.setAudioEncodingBitRate(pro.audioRate*1000);recorder.setAudioSamplingRate(44100);}
            recorder.setOrientationHint(pro.orientation==0?CameraUtil.orientation(characteristics,rotation):pro.orientation==1?CameraUtil.orientation(characteristics,0):CameraUtil.orientation(characteristics,90));
            recorder.setOnErrorListener((r,w,x)->worker.post(()->finish("Recorder error "+w+"/"+x)));
            recorder.setOnInfoListener((r,w,x)->worker.post(()->{if(!finished&&segments.info(r,w))finish("Recording limit reached");}));
            segments=new Segments(this,"","Geo_",pro.segment,bitrate+(audio?pro.audioRate*1000:0));segments.start(recorder);recorder.prepare(); format=size.getWidth()+"×"+size.getHeight()+" / "+fps+" fps";
            cm.openCamera(cameraId,new CameraDevice.StateCallback(){
                @Override public void onOpened(CameraDevice d){if(finished){d.close();return;}camera=d;configure(true);}
                @Override public void onDisconnected(CameraDevice d){d.close();finish("Camera disconnected");}
                @Override public void onError(CameraDevice d,int error){d.close();finish("Camera error "+error);}
            },worker);
            worker.postDelayed(()->{if(!recording&&!finished)finish("Camera start timeout");},15000);
        }catch(Exception e){finish("Start failed: "+e.getMessage());}
    }
    private void configure(boolean withPreview){
        try{
            Surface surface=recorder.getSurface();request=camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);request.addTarget(surface);
            request.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO);pro.controls(request,characteristics,front);android.util.Range<Integer>[] supported=characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);if(supported!=null){android.util.Range<Integer> best=null;for(android.util.Range<Integer> range:supported)if(range.contains(selectedFps)&&(best==null||Math.abs(range.getUpper()-selectedFps)+Math.abs(range.getLower()-selectedFps)<Math.abs(best.getUpper()-selectedFps)+Math.abs(best.getLower()-selectedFps)))best=range;if(best!=null)request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,best);}currentZoom=ZoomMath.clamp(auto?pro.minZoom:pro.manualZoom,CameraUtil.maxZoom(characteristics));CameraUtil.applyZoom(request,characteristics,currentZoom);
            ArrayList<Surface> outputs=new ArrayList<>();outputs.add(surface);
            if(withPreview){
                try{
                    Size[] sizes=characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(ImageFormat.YUV_420_888);
                    Size best=LivePreview.choose(sizes);
                    previewReader=ImageReader.newInstance(best.getWidth(),best.getHeight(),ImageFormat.YUV_420_888,2);
                    previewReader.setOnImageAvailableListener(reader->{
                        try(android.media.Image image=reader.acquireLatestImage()){
                            long now=SystemClock.elapsedRealtime();
                            if(image!=null && (previewRequested||snapshotRequested) && now-lastPreviewFrame>=150){
                                lastPreviewFrame=now;
                                Bitmap frame=LivePreview.bitmap(image,CameraUtil.orientation(characteristics,rotation),front);
                                if(previewRequested&&!finished)previewFrame=frame;
                                if(snapshotRequested&&!finished&&frame!=null){snapshotRequested=false;new Thread(()->{String msg;try{GalleryFiles.photo(this,frame);msg="Photo saved to Pictures/GeoCameraRecorder";}catch(Exception e){msg="Photo save failed: "+e.getMessage();}final String result=msg;main.post(()->android.widget.Toast.makeText(this,result,android.widget.Toast.LENGTH_LONG).show());},"GeoSnapshot").start();}
                            }
                        }catch(RuntimeException ignored){}
                    },worker);
                    Surface ps=previewReader.getSurface();outputs.add(ps);request.addTarget(ps);
                }catch(Exception e){closePreviewReader();configure(false);return;}
            }
            camera.createCaptureSession(outputs,new CameraCaptureSession.StateCallback(){
                @Override public void onConfigured(CameraCaptureSession s){
                    if(finished){s.close();return;}session=s;
                    try{session.setRepeatingRequest(request.build(),null,worker);recorder.start();recording=true;previewSupported=withPreview;started=SystemClock.elapsedRealtime();status=new Status(true,true,"Recording · "+format,started,currentZoom,null);
                        main.post(()->{if(status.recording){getSystemService(NotificationManager.class).notify(NOTIFICATION,notification("Recording video · Tap STOP & SAVE"));if(pro.toolbar){controls=new RecordingControls(RecorderService.this,false,false,front,pro.faceSize,()->worker.post(()->finish("Stopped")),RecorderService.this::togglePause);controls.show();}}});worker.post(zoomTick);worker.postDelayed(()->finish("Recording time limit reached"),minutes*60_000L);
                    }catch(Exception e){finish("Recording failed: "+e.getMessage());}
                }
                @Override public void onConfigureFailed(CameraCaptureSession s){s.close();if(finished)return;if(withPreview){closePreviewReader();configure(false);}else finish("Camera session configuration failed");}
            },worker);
        }catch(Exception e){if(withPreview&&!finished){closePreviewReader();configure(false);}else finish("Camera setup failed: "+e.getMessage());}
    }
    private void closePreviewReader(){if(previewReader!=null){try{previewReader.close();}catch(Exception ignored){}previewReader=null;}previewSupported=false;previewFrame=null;}
    private final Runnable zoomTick=new Runnable(){public void run(){
        if(finished||!recording)return;
        long now=SystemClock.elapsedRealtime();if(now-lastHealth>=5000){lastHealth=now;String warning=Health.warning(thisService());if(pro.protect&&warning!=null){finish(warning+" · safe stop");return;}}
        if(!paused){try{float min=Math.min(maxZoom,Math.max(1f,pro.minZoom));float z=ZoomMath.clamp(manualOverride!=null?manualOverride:auto?(customKeys!=null?Math.min(maxZoom,ZoomMath.keyframeValue(customKeys,now-started-pausedTotal,interval)):ZoomMath.pattern(now-started-pausedTotal,interval,min,maxZoom,pro.pattern,pro.hold*1000L)):pro.manualZoom,CameraUtil.maxZoom(characteristics));boolean changed=Math.abs(z-currentZoom)>=.015f;if(changed){CameraUtil.applyZoom(request,characteristics,z);currentZoom=z;}float[] f=focusPoint;focusPoint=null;if(f!=null){android.graphics.Rect r=characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);Integer regions=characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF);if(r!=null&&regions!=null&&regions>0&&ProSettings.has(characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES),CaptureRequest.CONTROL_AF_MODE_AUTO)){float fx=front?1-f[0]:f[0],fy=f[1];int angle=CameraUtil.orientation(characteristics,rotation);float sx=angle==90?fy:angle==180?1-fx:angle==270?1-fy:fx,sy=angle==90?1-fx:angle==180?1-fy:angle==270?fx:fy;int x=r.left+Math.round((.5f+(sx-.5f)/currentZoom)*(r.width()-1)),y=r.top+Math.round((.5f+(sy-.5f)/currentZoom)*(r.height()-1)),w=Math.max(10,r.width()/12);android.graphics.Rect box=new android.graphics.Rect(Math.max(r.left,x-w),Math.max(r.top,y-w),Math.min(r.right,x+w),Math.min(r.bottom,y+w));request.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_AUTO);request.set(CaptureRequest.CONTROL_AF_REGIONS,new android.hardware.camera2.params.MeteringRectangle[]{new android.hardware.camera2.params.MeteringRectangle(box,1000)});request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_START);session.capture(request.build(),null,worker);request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_IDLE);changed=true;}}if(changed)session.setRepeatingRequest(request.build(),null,worker);}catch(Exception e){android.util.Log.w("GeoCamera","Live camera control unavailable",e);}}
        status=new Status(true,true,(paused?"Paused · ":"Recording · ")+format,started,currentZoom,null);worker.postDelayed(this,150);
    }};
    private Context thisService(){return this;}
    private void finish(String reason){
        if(finished)return;finished=true;main.post(()->{if(controls!=null)controls.close();});snapshotRequested=false;previewRequested=false;worker.removeCallbacks(zoomTick);boolean valid=false;Uri saved=null;
        status=new Status(true,false,"Saving recording…",0,currentZoom,null);
        if(session!=null){try{session.stopRepeating();}catch(Exception ignored){}}
        if(recording && recorder!=null){try{recorder.stop();valid=true;}catch(Exception ignored){reason+=" · video could not be finalized";}}
        recording=false;
        if(session!=null){try{session.close();}catch(Exception ignored){}session=null;}
        if(camera!=null){camera.close();camera=null;}
        closePreviewReader();
        if(recorder!=null){try{recorder.release();}catch(Exception ignored){}recorder=null;}
        if(segments!=null){saved=segments.finish(valid);valid=segments.count>0;reason+=segments.error+" · "+segments.count+" completed file(s)";}
        if(lock!=null&&lock.isHeld())lock.release();
        String message=valid?reason+" · MP4 saved to Movies/GeoCameraRecorder":reason+" · No completed video saved";
        if(valid&&saved!=null)lastSaved=saved;
        final Uri result=saved;final String finalMessage=message;
        main.post(()->{status=new Status(false,false,finalMessage,0,1f,result);stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();});
    }
    @Override public void onDestroy(){if(worker!=null){worker.post(()->{if(!finished&&running)finish("Service stopped");worker.postDelayed(thread::quitSafely,2000);});}super.onDestroy();}
}
