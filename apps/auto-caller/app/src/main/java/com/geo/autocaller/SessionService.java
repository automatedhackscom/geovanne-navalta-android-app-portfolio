package com.geo.autocaller;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.util.*;

/** A user-started, visible session. Never restarts itself after process death. */
public final class SessionService extends Service {
    private static final String CHANNEL="geo_sessions";
    private static final int NOTIFICATION=41;
    private static final String START="com.geo.autocaller.START_SESSION";
    private static final String CANCEL="com.geo.autocaller.CANCEL_SESSION";
    private static final String END="com.geo.autocaller.END_SESSION";
    private static final String TOKEN="token";
    private static final CallEngine e=CallEngine.I;
    private static Request pending;
    private static final class Request {
        final List<CallEngine.Contact> contacts;
        final int seconds;
        final boolean background;
        final String token=UUID.randomUUID().toString();
        Request(List<CallEngine.Contact> c,int s,boolean b){contacts=new ArrayList<>(c);seconds=s;background=b;}
    }
    private String token,lastText="";
    private boolean promoted,closing;
    private NotificationManager nm;
    private PowerManager.WakeLock wake;
    private int wakeAttempt=-1,latestStartId;

    static void launch(Activity a,List<CallEngine.Contact> contacts,int seconds,boolean background){
        if(e.busy() || !e.calls.isEmpty() || !e.hasRole())return;
        Request r=new Request(contacts,seconds,background);
        pending=r;e.launching=true;e.status="Preparing session…";e.changed();
        try {a.startForegroundService(new Intent(a,SessionService.class).setAction(START).putExtra(TOKEN,r.token));}
        catch(RuntimeException ex){pending=null;e.stop("Unable to start phone service: "+ex.getClass().getSimpleName());}
    }
    @Override public void onCreate(){
        super.onCreate();e.init(this);nm=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Active calling session",NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Shows the active session and allows it to be stopped at any time.");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);nm.createNotificationChannel(channel);
        wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"GeoAutoCaller:sessionTimer");wake.setReferenceCounted(false);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        latestStartId=startId;
        String action=intent==null?null:intent.getAction();String id=intent==null?null:intent.getStringExtra(TOKEN);
        if(START.equals(action)){
            Request r=pending;
            if(r==null || !r.token.equals(id) || !e.launching || e.running){if(r!=null && r.token.equals(id))pending=null;if(!promoted)stopSelf(startId);return START_NOT_STICKY;}
            pending=null;token=r.token;closing=false;lastText="";
            try {
                startForeground(NOTIFICATION,notification("Preparing confirmed session",true),ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL);
                promoted=true;e.sessionService=this;e.backgroundEnabled=r.background;e.launching=false;
                if(!ready())e.stop("Phone role or notification access is unavailable");else e.start(r.contacts,r.seconds);
            } catch(RuntimeException ex){e.launching=false;e.stop("Phone service could not start: "+ex.getClass().getSimpleName());finish();}
            return START_NOT_STICKY;
        }
        if(promoted && token!=null && token.equals(id) && e.sessionService==this){
            if(CANCEL.equals(action))e.stop("Automation cancelled from notification; current call left untouched");
            else if(END.equals(action))e.stopAndEnd();
        } else if(!promoted)stopSelf(startId);
        return START_NOT_STICKY;
    }
    boolean ready(){
        if(!promoted || closing || !e.hasRole() || checkSelfPermission(Manifest.permission.CALL_PHONE)!=PackageManager.PERMISSION_GRANTED)return false;
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
        NotificationChannel ch=nm.getNotificationChannel(CHANNEL);
        return nm.areNotificationsEnabled() && ch!=null && ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    private PendingIntent action(String action,int request){
        Intent i=new Intent(this,SessionService.class).setAction(action).putExtra(TOKEN,token);
        return PendingIntent.getService(this,request,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification notification(String message,boolean preparing){
        PendingIntent open=PendingIntent.getActivity(this,40,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification publicVersion=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_phone)
                .setContentTitle("Geo Auto Caller").setContentText("Calling session is active").setOngoing(true).setContentIntent(open).build();
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_phone)
                .setContentTitle("Geo Auto Caller • "+(preparing?"Preparing":"Session active"))
                .setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message)).setColor(0xffE7C889)
                .setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion)
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).setShowWhen(false);
        if(!preparing){
            b.addAction(new Notification.Action.Builder(null,"Cancel queue",action(CANCEL,42)).build());
            b.addAction(new Notification.Action.Builder(null,"Stop & end",action(END,43)).build());
            b.setProgress(Math.max(1,e.total),e.attempted,false);
        }
        return b.build();
    }
    void refresh(){
        if(!promoted || closing)return;
        if(!e.running){finish();return;}
        if(!ready()){e.stop("Phone role or session notification disabled; automation stopped");return;}
        // Keep CPU awake only for the current unanswered attempt / short transition, not indefinitely.
        boolean needsWake=!e.answered && (e.deadline>0 || (e.pending!=null && e.tracked==null) || e.timeoutFired || e.waitingForRemoval);
        if(needsWake){
            if(!wake.isHeld() || wakeAttempt!=e.attempted){releaseWake();wake.acquire(160_000L);wakeAttempt=e.attempted;}
        } else releaseWake();
        String message=e.attempted+" / "+e.total+" • "+e.status+(e.deadline>0?" • "+e.remaining()+"s remaining":"");
        if(!message.equals(lastText)){lastText=message;try{nm.notify(NOTIFICATION,notification(message,false));}catch(SecurityException ex){e.stop("Session notification unavailable; automation stopped");}}
    }
    private void releaseWake(){if(wake!=null&&wake.isHeld())wake.release();wakeAttempt=-1;}
    private void finish(){
        if(closing)return;closing=true;releaseWake();
        if(e.sessionService==this)e.sessionService=null;
        if(promoted)stopForeground(STOP_FOREGROUND_REMOVE);promoted=false;
        stopSelfResult(latestStartId);
    }
    @Override public void onTaskRemoved(Intent rootIntent){
        if(e.sessionService==this && e.running)e.stop("App removed from recent tasks; automation stopped");
        else if(e.launching){pending=null;e.stop("App removed before session started");}
        super.onTaskRemoved(rootIntent);
    }
    @Override public void onDestroy(){
        releaseWake();closing=true;
        if(e.sessionService==this){e.sessionService=null;if(e.running)e.stop("Phone session service stopped; automation cancelled");}
        if(promoted)stopForeground(STOP_FOREGROUND_REMOVE);promoted=false;
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
