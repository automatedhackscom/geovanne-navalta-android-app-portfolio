package com.geo.countdown;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.*;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.Size;
import android.view.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.*;

/** Explicitly armed, local-only visual documentation. Never restarts itself after process death. */
public final class CaptureService extends Service {
    static final String ARM="arm", DISARM="disarm";
    static volatile CaptureService active;
    static boolean armed(){return active!=null && !active.stopping;}
    static String status(){
        CaptureService s=active;
        if(s==null||s.stopping)return "Capture inactive — arm before starting";
        return "Screen: "+(s.screenReady?"ready":"off/unavailable")+" • Camera: "+(s.cameraReady?"ready":"off/unavailable");
    }
    private HandlerThread thread;
    private Handler worker;
    private volatile boolean stopping,screenReady,cameraReady;
    private TaskStore store;
    private MediaProjection projection;
    private VirtualDisplay virtual;
    private ImageReader screenReader,jpegReader;
    private Image latest;
    private long latestTime;
    private int screenW,screenH,density;
    private final ArrayDeque<TaskStore.Event> screens=new ArrayDeque<>(),cameras=new ArrayDeque<>();
    private TaskStore.Event cameraEvent;
    private CameraDevice camera;
    private CameraCaptureSession cameraSession;
    private ImageReader previewReader;
    private Surface preview;
    private int generation;
    private boolean finishWhenIdle;
    private final Handler main=new Handler(Looper.getMainLooper());
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();store=TaskStore.get(this);store.migrateLegacy();
        thread=new HandlerThread("GeoVisualCapture");thread.start();worker=new Handler(thread.getLooper());
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("capture","Visual capture controls",NotificationManager.IMPORTANCE_LOW));
    }
    private Notification notification(){
        PendingIntent stop=PendingIntent.getService(this,32,new Intent(this,CaptureService.class).setAction(DISARM),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"capture").setSmallIcon(R.drawable.ic_timer_notification)
            .setContentTitle("Geo visual documentation enabled").setContentText(status())
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(TimerService.open(this))
            .addAction(0,"Stop capture",stop).build();
    }
    private void updateNotice(){
        if(!stopping)try{getSystemService(NotificationManager.class).notify(31,notification());}catch(RuntimeException ignored){}
    }
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i==null||DISARM.equals(i.getAction())){disarm();return START_NOT_STICKY;}
        if(!ARM.equals(i.getAction())||active!=null){if(active==null)stopSelf();return START_NOT_STICKY;}
        NotificationManager notices=getSystemService(NotificationManager.class);
        if(!notices.areNotificationsEnabled()||notices.getNotificationChannel("capture").getImportance()==NotificationManager.IMPORTANCE_NONE){stopSelf();return START_NOT_STICKY;}
        boolean screen=i.getBooleanExtra("screen",false),cam=i.getBooleanExtra("camera",false)
            && checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;
        Intent grant=i.getParcelableExtra("projection");
        screen=screen&&grant!=null;
        if(!screen&&!cam){stopSelf();return START_NOT_STICKY;}
        int types=(screen?ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION:0)|(cam&&Build.VERSION.SDK_INT>=30?ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA:0);
        try{
            if(Build.VERSION.SDK_INT>=29&&types!=0)startForeground(31,notification(),types);else startForeground(31,notification());
        }catch(RuntimeException e){android.util.Log.w("GeoCapture","Foreground capture permission unavailable",e);stopSelf();return START_NOT_STICKY;}
        active=this;cameraReady=cam;
        final boolean share=screen;final Intent token=grant;
        worker.post(()->{
            if(share&&!stopping)try{openProjection(token);}catch(RuntimeException e){android.util.Log.w("GeoCapture","Projection unavailable",e);closeProjection();}
            updateNotice();
        });
        return START_NOT_STICKY;
    }
    static void dispatch(Context context,String id){
        TaskStore store=TaskStore.get(context);
        TaskStore.Event e=store.event(id);if(e==null)return;
        CaptureService s=active;
        if(s==null||s.stopping){
            if("QUEUED".equals(e.screenStatus))store.result(id,"screen","NOT_ARMED",null,0);
            if("QUEUED".equals(e.cameraStatus))store.result(id,"camera","NOT_ARMED",null,0);
            return;
        }
        if(!s.worker.post(()->s.enqueue(e))){
            if("QUEUED".equals(e.screenStatus))store.result(id,"screen","INTERRUPTED",null,0);
            if("QUEUED".equals(e.cameraStatus))store.result(id,"camera","INTERRUPTED",null,0);
        }
    }
    private boolean locked(){
        return !getSystemService(PowerManager.class).isInteractive()||getSystemService(KeyguardManager.class).isDeviceLocked();
    }
    private void enqueue(TaskStore.Event e){
        boolean unavailable=stopping||locked();
        if(!e.kind.equals("COMPLETED")&&!e.kind.equals("STOP"))finishWhenIdle=false;
        if("QUEUED".equals(e.screenStatus)){
            if(unavailable||!screenReady)store.result(e.id,"screen",stopping?"INTERRUPTED":unavailable?"LOCKED":"UNAVAILABLE",null,0);
            else if(screens.size()>=12)store.result(e.id,"screen","BUSY",null,0);
            else {
                store.result(e.id,"screen","CAPTURING",null,0);screens.add(e);
                if(latest!=null&&Math.abs(latestTime-e.wall)<=1000)saveScreen();
                worker.postDelayed(()->{if(screens.remove(e)){store.result(e.id,"screen","NO_FRAME",null,0);maybeFinish();}},3500);
            }
        }
        if("QUEUED".equals(e.cameraStatus)){
            if(unavailable||!cameraReady)store.result(e.id,"camera",stopping?"INTERRUPTED":unavailable?"LOCKED":"UNAVAILABLE",null,0);
            else if(cameras.size()>=12)store.result(e.id,"camera","BUSY",null,0);
            else {cameras.add(e);nextCamera();}
        }
        if(e.kind.equals("COMPLETED")||e.kind.equals("STOP")){
            TaskStore.Task t=store.active();
            finishWhenIdle=t==null||"COMPLETED".equals(t.status);
        }
        maybeFinish();
    }
    private void maybeFinish(){
        if(finishWhenIdle&&screens.isEmpty()&&cameras.isEmpty()&&cameraEvent==null)
            main.post(()->{TaskStore.Task t=store.active();if(t==null||"COMPLETED".equals(t.status))disarm();});
    }
    private final MediaProjection.Callback projectionCallback=new MediaProjection.Callback(){
        @Override public void onStop(){closeProjection();updateNotice();main.post(()->disarm());}
        @Override public void onCapturedContentResize(int w,int h){if(w>0&&h>0)resizeProjection(w,h);}
    };
    private int[] screenSize(){
        WindowManager wm=getSystemService(WindowManager.class);
        if(Build.VERSION.SDK_INT>=30){Rect b=wm.getMaximumWindowMetrics().getBounds();return new int[]{b.width(),b.height()};}
        android.util.DisplayMetrics m=new android.util.DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(m);return new int[]{m.widthPixels,m.heightPixels};
    }
    private void openProjection(Intent token){
        projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,token);
        if(projection==null)throw new IllegalStateException("No projection");
        projection.registerCallback(projectionCallback,worker);
        int[] size=screenSize();density=getResources().getDisplayMetrics().densityDpi;
        newScreenReader(size[0],size[1]);
        virtual=projection.createVirtualDisplay("GeoCountdownCapture",screenW,screenH,density,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,screenReader.getSurface(),null,worker);
        screenReady=virtual!=null;
    }
    private void newScreenReader(int w,int h){
        int max=State.p(this).getInt("capture_resolution",1920);
        float scale=Math.min(1f,max/(float)Math.max(w,h));screenW=Math.max(2,Math.round(w*scale));screenH=Math.max(2,Math.round(h*scale));
        screenReader=ImageReader.newInstance(screenW,screenH,PixelFormat.RGBA_8888,3);
        screenReader.setOnImageAvailableListener(reader->{
            try{
                Image image=reader.acquireLatestImage();if(image==null)return;
                if(latest!=null)latest.close();latest=image;latestTime=System.currentTimeMillis();
                if(stopping||locked()){latest.close();latest=null;return;}
                while(!screens.isEmpty())saveScreen();
            }catch(RuntimeException ex){android.util.Log.w("GeoCapture","Frame unavailable",ex);}
        },worker);
    }
    private void resizeProjection(int w,int h){
        if(virtual==null||stopping)return;
        int max=State.p(this).getInt("capture_resolution",1920);
        float scale=Math.min(1f,max/(float)Math.max(w,h));
        if(Math.max(2,Math.round(w*scale))==screenW&&Math.max(2,Math.round(h*scale))==screenH)return;
        try{
            virtual.setSurface(null);if(latest!=null){latest.close();latest=null;}if(screenReader!=null)screenReader.close();
            newScreenReader(w,h);virtual.resize(screenW,screenH,density);virtual.setSurface(screenReader.getSurface());
        }catch(RuntimeException ex){closeProjection();updateNotice();}
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(Build.VERSION.SDK_INT<34&&worker!=null){int[] size=screenSize();worker.post(()->resizeProjection(size[0],size[1]));}
    }
    private void saveScreen(){
        TaskStore.Event e=screens.poll();if(e==null)return;
        if(latest==null||locked()||stopping){store.result(e.id,"screen","UNAVAILABLE",null,0);maybeFinish();return;}
        Bitmap full=null,cut=null;
        try{
            Image.Plane plane=latest.getPlanes()[0];int w=latest.getWidth(),h=latest.getHeight();
            int padded=plane.getRowStride()/plane.getPixelStride();
            full=Bitmap.createBitmap(padded,h,Bitmap.Config.ARGB_8888);
            ByteBuffer buffer=plane.getBuffer();buffer.rewind();
            // Some producers omit final-row padding. Copy row data explicitly in that case.
            if(buffer.remaining()<padded*h*4){
                ByteBuffer packed=ByteBuffer.allocateDirect(w*h*4);
                for(int y=0;y<h;y++){buffer.position(y*plane.getRowStride());buffer.limit(y*plane.getRowStride()+w*4);packed.put(buffer);buffer.limit(buffer.capacity());}
                packed.flip();full.recycle();full=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);full.copyPixelsFromBuffer(packed);
            }else full.copyPixelsFromBuffer(buffer);
            cut=Bitmap.createBitmap(full,0,0,w,h);
            writeBitmap(e,"screen",cut,latestTime);
        }catch(Exception|OutOfMemoryError ex){store.result(e.id,"screen","FAILED",null,0);android.util.Log.w("GeoCapture","Screenshot failed",ex);}
        finally{if(cut!=null&&cut!=full)cut.recycle();if(full!=null)full.recycle();maybeFinish();}
    }
    private void closeProjection(){
        screenReady=false;
        if(latest!=null){latest.close();latest=null;}
        if(virtual!=null){virtual.release();virtual=null;}
        if(screenReader!=null){screenReader.close();screenReader=null;}
        MediaProjection p=projection;projection=null;if(p!=null){try{p.unregisterCallback(projectionCallback);p.stop();}catch(RuntimeException ignored){}}
        while(!screens.isEmpty())store.result(screens.remove().id,"screen","PROJECTION_ENDED",null,0);
        maybeFinish();
    }
    private void nextCamera(){
        if(cameraEvent!=null)return;
        cameraEvent=cameras.poll();if(cameraEvent==null){maybeFinish();return;}
        if(stopping||locked()||!cameraReady){cameraFinish("UNAVAILABLE");return;}
        if(System.currentTimeMillis()-cameraEvent.wall>12000){cameraFinish("STALE_EVENT");return;}
        store.result(cameraEvent.id,"camera","CAPTURING",null,0);
        int gen=++generation;
        worker.postDelayed(()->{if(gen==generation&&cameraEvent!=null)cameraFinish("TIMEOUT");},9000);
        try{
            CameraManager manager=getSystemService(CameraManager.class);
            int facing=State.p(this).getBoolean("camera_front",true)?CameraCharacteristics.LENS_FACING_FRONT:CameraCharacteristics.LENS_FACING_BACK;
            String selected=null;CameraCharacteristics chars=null;
            for(String id:manager.getCameraIdList()){
                CameraCharacteristics c=manager.getCameraCharacteristics(id);
                if(Objects.equals(c.get(CameraCharacteristics.LENS_FACING),facing)){selected=id;chars=c;break;}
            }
            if(selected==null||chars==null){cameraFinish("NO_CAMERA");return;}
            StreamConfigurationMap map=chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if(map==null){cameraFinish("NO_CAMERA");return;}
            Size pic=chooseSize(map.getOutputSizes(ImageFormat.JPEG),State.p(this).getInt("capture_resolution",1920));
            Size pre=chooseSize(map.getOutputSizes(ImageFormat.YUV_420_888),640);
            jpegReader=ImageReader.newInstance(pic.getWidth(),pic.getHeight(),ImageFormat.JPEG,2);
            jpegReader.setOnImageAvailableListener(reader->{
                if(gen!=generation)return;
                try(Image img=reader.acquireLatestImage()){
                    if(img==null)return;
                    if(stopping||locked()){cameraFinish("LOCKED");return;}
                    ByteBuffer data=img.getPlanes()[0].getBuffer();byte[] bytes=new byte[data.remaining()];data.get(bytes);
                    Bitmap bitmap=decodeCamera(bytes);
                    if(bitmap==null)throw new IOException("Invalid JPEG");
                    try{writeBitmap(cameraEvent,"camera",bitmap,System.currentTimeMillis());}finally{bitmap.recycle();}
                    cameraFinish(null);
                }catch(Exception|OutOfMemoryError ex){cameraFinish("FAILED");}
            },worker);
            previewReader=ImageReader.newInstance(pre.getWidth(),pre.getHeight(),ImageFormat.YUV_420_888,2);
            previewReader.setOnImageAvailableListener(r->{try(Image frame=r.acquireLatestImage()){}catch(RuntimeException ignored){}},worker);
            preview=previewReader.getSurface();
            final int orientation=jpegOrientation(chars);
            manager.openCamera(selected,new CameraDevice.StateCallback(){
                @Override public void onOpened(CameraDevice dev){
                    if(gen!=generation||stopping){dev.close();return;}camera=dev;
                    try{dev.createCaptureSession(Arrays.asList(preview,jpegReader.getSurface()),new CameraCaptureSession.StateCallback(){
                        @Override public void onConfigured(CameraCaptureSession session){
                            if(gen!=generation||stopping){session.close();return;}cameraSession=session;
                            try{
                                CaptureRequest.Builder warm=dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);warm.addTarget(preview);
                                session.setRepeatingRequest(warm.build(),null,worker);
                                worker.postDelayed(()->{
                                    if(gen!=generation||stopping)return;
                                    if(locked()){cameraFinish("LOCKED");return;}
                                    try{
                                        CaptureRequest.Builder shot=dev.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                                        shot.addTarget(jpegReader.getSurface());shot.set(CaptureRequest.JPEG_ORIENTATION,orientation);
                                        shot.set(CaptureRequest.JPEG_QUALITY,(byte)State.p(CaptureService.this).getInt("capture_quality",90));
                                        session.stopRepeating();session.capture(shot.build(),new CameraCaptureSession.CaptureCallback(){
                                            @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest r,CaptureFailure f){if(gen==generation)cameraFinish("FAILED");}
                                        },worker);
                                    }catch(Exception ex){cameraFinish("FAILED");}
                                },500);
                            }catch(Exception ex){cameraFinish("FAILED");}
                        }
                        @Override public void onConfigureFailed(CameraCaptureSession session){session.close();if(gen==generation)cameraFinish("FAILED");}
                    },worker);}catch(Exception ex){cameraFinish("FAILED");}
                }
                @Override public void onDisconnected(CameraDevice dev){dev.close();if(gen==generation)cameraFinish("CAMERA_BUSY");}
                @Override public void onError(CameraDevice dev,int error){dev.close();if(gen==generation)cameraFinish("CAMERA_ERROR_"+error);}
            },worker);
        }catch(Exception ex){android.util.Log.w("GeoCapture","Camera unavailable",ex);cameraFinish("CAMERA_UNAVAILABLE");}
    }
    private Bitmap decodeCamera(byte[] bytes)throws IOException{
        Bitmap original=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
        if(original==null)return null;
        android.media.ExifInterface exif=new android.media.ExifInterface(new ByteArrayInputStream(bytes));
        int orientation=exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,android.media.ExifInterface.ORIENTATION_NORMAL);
        Matrix m=new Matrix();
        switch(orientation){
            case android.media.ExifInterface.ORIENTATION_ROTATE_90:m.postRotate(90);break;
            case android.media.ExifInterface.ORIENTATION_ROTATE_180:m.postRotate(180);break;
            case android.media.ExifInterface.ORIENTATION_ROTATE_270:m.postRotate(270);break;
            case android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL:m.postScale(-1,1);break;
            case android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL:m.postScale(1,-1);break;
            case android.media.ExifInterface.ORIENTATION_TRANSPOSE:m.postRotate(90);m.postScale(-1,1);break;
            case android.media.ExifInterface.ORIENTATION_TRANSVERSE:m.postRotate(270);m.postScale(-1,1);break;
            default:return original;
        }
        Bitmap rotated=Bitmap.createBitmap(original,0,0,original.getWidth(),original.getHeight(),m,true);
        if(rotated!=original)original.recycle();return rotated;
    }
    private Size chooseSize(Size[] sizes,int max){
        if(sizes==null||sizes.length==0)throw new IllegalArgumentException("No output sizes");
        Size best=null,small=sizes[0];
        for(Size s:sizes){
            long pixels=(long)s.getWidth()*s.getHeight(),old=(long)small.getWidth()*small.getHeight();
            if(pixels<old)small=s;
            if(Math.max(s.getWidth(),s.getHeight())<=max&&(best==null||pixels>(long)best.getWidth()*best.getHeight()))best=s;
        }return best==null?small:best;
    }
    private int jpegOrientation(CameraCharacteristics c){
        int rotation=getSystemService(WindowManager.class).getDefaultDisplay().getRotation();
        int degrees=rotation==Surface.ROTATION_90?90:rotation==Surface.ROTATION_180?180:rotation==Surface.ROTATION_270?270:0;
        int sensor=Objects.requireNonNull(c.get(CameraCharacteristics.SENSOR_ORIENTATION));
        boolean front=Objects.equals(c.get(CameraCharacteristics.LENS_FACING),CameraCharacteristics.LENS_FACING_FRONT);
        return (sensor+(front?degrees:-degrees)+360)%360;
    }
    private void cameraFinish(String failure){
        generation++;
        if(failure!=null&&cameraEvent!=null)store.result(cameraEvent.id,"camera",failure,null,0);
        cameraEvent=null;
        if(cameraSession!=null){cameraSession.close();cameraSession=null;}
        if(camera!=null){camera.close();camera=null;}
        if(jpegReader!=null){jpegReader.close();jpegReader=null;}
        if(previewReader!=null){previewReader.close();previewReader=null;}preview=null;
        if(!stopping)worker.postDelayed(this::nextCamera,180);
    }
    private void writeBitmap(TaskStore.Event e,String type,Bitmap input,long time)throws IOException{
        if(stopping||locked()){store.result(e.id,type,"INTERRUPTED",null,0);return;}
        Bitmap image=input;
        try{
            if(State.p(this).getBoolean("capture_watermark",false)){
                image=input.copy(Bitmap.Config.ARGB_8888,true);Canvas c=new Canvas(image);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                int size=Math.max(15,image.getWidth()/45);p.setTextSize(size);p.setColor(0xbb101522);
                c.drawRect(0,image.getHeight()-size*2f,image.getWidth(),image.getHeight(),p);p.setColor(Color.WHITE);
                c.drawText("Geo • "+e.kind+" • "+new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).format(new Date(time)),size/2f,image.getHeight()-size/2f,p);
            }
            boolean png=State.p(this).getBoolean("capture_png",false);
            File dir=new File(getFilesDir(),"captures");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Storage unavailable");
            String name=e.id+"_"+type+(png?".png":".jpg");
            File target=new File(dir,name),temp=new File(dir,name+".tmp");
            try{
                try(FileOutputStream out=new FileOutputStream(temp)){
                    if(!image.compress(png?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG,State.p(this).getInt("capture_quality",90),out))throw new IOException("Encoding failed");
                    out.getFD().sync();
                }
                if(stopping||locked()){store.result(e.id,type,"INTERRUPTED",null,0);return;}
                if(!temp.renameTo(target))throw new IOException("Save failed");
                store.result(e.id,type,"SAVED",name,time);
            }finally{if(temp.exists())temp.delete();}
        }finally{if(image!=input&&image!=null)image.recycle();}
    }
    private void disarm(){
        if(stopping)return;stopping=true;if(active==this)active=null;
        if(worker!=null)worker.post(()->{
            closeProjection();cameraReady=false;cameraFinish("INTERRUPTED");
            while(!cameras.isEmpty())store.result(cameras.remove().id,"camera","INTERRUPTED",null,0);
        });
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onDestroy(){
        if(!stopping){stopping=true;if(active==this)active=null;worker.post(()->{
            closeProjection();cameraReady=false;cameraFinish("INTERRUPTED");
            while(!cameras.isEmpty())store.result(cameras.remove().id,"camera","INTERRUPTED",null,0);
        });}
        if(thread!=null)thread.quitSafely();super.onDestroy();
    }
}
