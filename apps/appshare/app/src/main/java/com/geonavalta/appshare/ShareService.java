package com.geonavalta.appshare;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class ShareService extends Service {
    static final String STOP="com.geonavalta.appshare.STOP";
    static final String CHANNEL="wifi_share";
    static final int NOTIFICATION=41;
    static volatile TransferServer current;
    static volatile DirectServer direct;
    static volatile String status="No active Wi-Fi session";
    static volatile boolean starting=false;
    private final AtomicInteger generation=new AtomicInteger();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean destroyed;
    private PowerManager.WakeLock wakeLock;
    private final Runnable tick=new Runnable(){
        public void run(){
            if(destroyed)return;
            TransferServer s=current;
            if(s!=null){
                if(!s.active()){status="Wi-Fi session expired";stopSelf();return;}
                getSystemService(NotificationManager.class).notify(NOTIFICATION,notification(
                    s.itemCount()+" apps • "+s.completed.get()+" downloads • "+FilesUtil.human(s.sentBytes.get())));
            }
            DirectServer d=direct;
            if(d!=null){
                if(!d.active()){status="Direct pairing expired";stopSelf();return;}
                getSystemService(NotificationManager.class).notify(NOTIFICATION,notification(
                    d.itemCount()+" apps • "+d.completed.get()+" streams • "+FilesUtil.human(d.sentBytes.get())));
            }
            handler.postDelayed(this,2000);
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL,"Wi-Fi sharing",NotificationManager.IMPORTANCE_LOW));
        handler.post(tick);
    }
    private Notification notification(String detail){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,ShareService.class).setAction(STOP),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_transfer)
            .setContentTitle("Geo AppShare • Wi-Fi").setContentText(detail).setContentIntent(open)
            .addAction(new Notification.Action.Builder(null,"Stop sharing",stop).build())
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_SERVICE).build();
    }
    @Override public int onStartCommand(Intent in,int flags,int id){
        if(in==null||STOP.equals(in.getAction())){status="Wi-Fi session stopped";stopSelf();return START_NOT_STICKY;}
        TransferServer prev=current;current=null;if(prev!=null)prev.close();
        DirectServer old=direct;direct=null;if(old!=null)old.close();
        int gen=generation.incrementAndGet();
        starting=true;status="Preparing secure-link session…";
        startForeground(NOTIFICATION,notification("Preparing Wi-Fi transfer…"));
        String ip=in.getStringExtra("ip"),folder=in.getStringExtra("folder");
        int mins=in.getIntExtra("minutes",15);
        ArrayList<String> packages=in.getStringArrayListExtra("directPackages");
        if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();
        wakeLock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"GeoAppShare:WiFi");
        wakeLock.acquire((Math.max(1,Math.min(60,mins))+2L)*60000L);
        worker.execute(()->{
            if(packages!=null){
                DirectTls tls=null;DirectServer created=null;
                try{
                    if(packages.isEmpty()||packages.size()>DirectWire.MAX_APPS)throw new IOException("Invalid app selection");
                    List<DirectServer.Source> sources=new ArrayList<>();
                    Map<String,AppArchive.App> installed=new HashMap<>();
                    for(AppArchive.App a:AppArchive.list(this))installed.put(a.pkg,a);
                    for(String pkg:new LinkedHashSet<>(packages)){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
                        AppArchive.App a=installed.get(pkg);
                        if(a==null)throw new IOException("App is no longer installed: "+pkg);
                        List<File> files=new ArrayList<>();
                        files.add(new File(a.info.sourceDir));
                        if(a.info.splitSourceDirs!=null)for(String path:a.info.splitSourceDirs)files.add(new File(path));
                        if(files.size()>DirectWire.MAX_PARTS)throw new IOException("Too many package parts: "+a.label);
                        List<DirectWire.Part> parts=new ArrayList<>();
                        for(File f:files){
                            if(!f.isFile()||!f.canRead())throw new IOException("Package is not readable: "+a.label);
                            parts.add(new DirectWire.Part(f.length(),FilesUtil.sha(f)));
                        }
                        String label=a.label.replaceAll("[\\p{Cntrl}]"," ").trim();
                        if(label.isEmpty())label=a.pkg;
                        DirectWire.Item item=new DirectWire.Item(a.pkg,label.substring(0,Math.min(256,label.length())),
                            a.version.substring(0,Math.min(128,a.version.length())),parts);
                        sources.add(new DirectServer.Source(item,files));
                    }
                    tls=new DirectTls();DirectTls key=tls;
                    created=new DirectServer(ip,sources,mins,tls.context,tls.fingerprint,key::close);
                    DirectServer result=created;
                    handler.post(()->{
                        if(destroyed||gen!=generation.get()){result.close();return;}
                        direct=result;starting=false;status="Encrypted direct pairing is ready";
                    });
                }catch(Exception e){
                    if(created!=null)created.close();else if(tls!=null)tls.close();
                    handler.post(()->{
                        if(destroyed||gen!=generation.get())return;
                        starting=false;status="Direct pairing failed: "+e.getMessage();stopSelf();
                    });
                }
                return;
            }
            TransferServer created=null;
            try{
                if(folder==null||!folder.matches("[0-9a-f-]{36}"))throw new IOException("Invalid transfer folder");
                File dir=new File(AppArchive.vault(this),folder);
                File[] list=dir.listFiles(f->f.isFile()&&FilesUtil.artifact(f.getName()));
                if(list==null||list.length==0)throw new IOException("No prepared APKs");
                Arrays.sort(list,Comparator.comparing(File::getName));
                created=new TransferServer(ip,Arrays.asList(list),mins);
                TransferServer result=created;
                handler.post(()->{
                    if(destroyed||gen!=generation.get()){result.close();return;}
                    current=result;starting=false;status="Wi-Fi sharing is ready";
                });
            }catch(Exception e){
                if(created!=null)created.close();
                handler.post(()->{
                    if(destroyed||gen!=generation.get())return;
                    starting=false;status="Wi-Fi failed: "+e.getMessage();stopSelf();
                });
            }
        });
        return START_NOT_STICKY;
    }
    @Override public void onTimeout(int startId,int fgsType){status="Android ended the sharing service";stopSelf();}
    @Override public void onDestroy(){
        destroyed=true; generation.incrementAndGet();handler.removeCallbacks(tick);
        TransferServer s=current;current=null;if(s!=null)s.close();
        DirectServer d=direct;direct=null;if(d!=null)d.close();
        starting=false;worker.shutdownNow();
        if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
    @Override public IBinder onBind(Intent i){return null;}
}
