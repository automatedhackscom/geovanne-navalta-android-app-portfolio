package com.geo.countdown;
import android.app.*;
import android.content.*;
import android.os.*;
import android.media.*;
import java.math.BigInteger;

public class TimerService extends Service {
    final Handler h=new Handler(Looper.getMainLooper());
    AudioTrack audio; Vibrator vibrator; boolean alarming; PowerManager.WakeLock lock;
    TaskStore store;
    FloatingOverlay overlay;
    static final int NOTIFICATION_ID=10;
    static void channels(Context c){
        NotificationManager n=c.getSystemService(NotificationManager.class);
        NotificationChannel controls=new NotificationChannel("timer","Countdown controls",NotificationManager.IMPORTANCE_LOW);
        controls.setSound(null,null);n.createNotificationChannel(controls);
        NotificationChannel done=new NotificationChannel("timer_done","Countdown completion",NotificationManager.IMPORTANCE_HIGH);
        n.createNotificationChannel(done);
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){super.onCreate();store=TaskStore.get(this);store.migrateLegacy();channels(this);overlay=new FloatingOverlay(this);}
    static PendingIntent open(Context c){
        return PendingIntent.getActivity(c,1,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    PendingIntent action(String a,int id,TaskStore.Task t){
        return PendingIntent.getForegroundService(this,id,new Intent(this,TimerService.class).setAction(a)
                .putExtra("task_id",t.id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    Notification notification(){
        TaskStore.Task t=store.active();
        String mode=t==null?"READY":t.status;
        String rem=State.format(State.remaining(this,t));
        Notification.Builder b=new Notification.Builder(this,"timer").setSmallIcon(R.drawable.ic_timer_notification)
            .setContentTitle("COMPLETED".equals(mode)?"Time is up!":"Geo Countdown")
            .setContentText(rem.length()>50?mode+" • "+rem.substring(0,24)+"… seconds":mode+" • "+rem+" seconds")
            .setOngoing(!"COMPLETED".equals(mode)).setOnlyAlertOnce(true).setContentIntent(open(this));
        if(t!=null){
            if("RUNNING".equals(mode))b.addAction(0,"Pause",action("pause",2,t));
            if("PAUSED".equals(mode))b.addAction(0,"Resume",action("resume",3,t));
            b.addAction(0,"COMPLETED".equals(mode)?"Dismiss":"Stop",action("stop",4,t));
        }
        return b.build();
    }
    static void postMissed(Context c){
        channels(c);
        TaskStore.Task t=TaskStore.get(c).active();
        try{c.getSystemService(NotificationManager.class).notify(11,
            new Notification.Builder(c,"timer_done").setSmallIcon(R.drawable.ic_timer_notification)
            .setContentTitle("Time is up!").setContentText("Countdown completed")
            .setAutoCancel(true).setContentIntent(open(c)).build());}catch(SecurityException ignored){}
    }
    static PendingIntent alarmIntent(Context c){
        return PendingIntent.getBroadcast(c,9,new Intent(c,AlarmReceiver.class).setAction("com.geo.countdown.WAKEUP"),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void schedule(Context c){
        AlarmManager a=c.getSystemService(AlarmManager.class);
        a.cancel(alarmIntent(c));
        TaskStore.Task t=TaskStore.get(c).active();
        if(t!=null && "RUNNING".equals(t.status)){
            long end=SystemClock.elapsedRealtime()+SecondsMath.alarmDelay(State.remaining(c,t));
            try {
                if(Build.VERSION.SDK_INT<31||a.canScheduleExactAlarms())
                    a.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,end,alarmIntent(c));
                else a.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,end,alarmIntent(c));
            } catch(SecurityException e){
                a.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,end,alarmIntent(c));
            }
        }
    }
    final Runnable tick=new Runnable(){
        @Override public void run(){
            TaskStore.Task t=store.active();
            if(t!=null && "RUNNING".equals(t.status) && State.remaining(TimerService.this,t).signum()==0){
                if(store.apply("complete")) schedule(TimerService.this);
                t=store.active();
            }
            if(t==null){endService();return;}
            overlay.update(t);
            if("COMPLETED".equals(t.status)){
                if(t.alarmUntil>System.currentTimeMillis()){
                    if(!alarming)play(t.alarmUntil-System.currentTimeMillis());
                } else {
                    boolean missed=t.alarmUntil>0&&!alarming;
                    store.apply("silence");
                    silence();if(missed)postMissed(TimerService.this);endService();return;
                }
            } else if(alarming){silence();}
            getSystemService(NotificationManager.class).notify(NOTIFICATION_ID,notification());
            h.postDelayed(this,1000);
        }
    };
    @Override public int onStartCommand(Intent i,int flags,int id){
        startForeground(NOTIFICATION_ID,notification());
        String a=i==null||i.getAction()==null?"restore":i.getAction();
        TaskStore.Task t=store.active();
        String intended=i==null?null:i.getStringExtra("task_id");
        if(intended!=null && (t==null||!intended.equals(t.id)))a="restore";
        if(t!=null && "RUNNING".equals(t.status)){
            store.apply("rebase");
            if(State.remaining(this,store.active()).signum()==0)store.apply("complete");
        }
        if("start".equals(a)||"reset".equals(a)||"stop".equals(a)){silence();getSystemService(NotificationManager.class).cancel(11);}
        store.apply(a);
        schedule(this);h.removeCallbacks(tick);tick.run();
        return store.active()==null?START_NOT_STICKY:START_STICKY;
    }
    void endService(){
        h.removeCallbacks(tick);overlay.close();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    void play(long durationMs){
        if(alarming)return;alarming=true;
        try{
            lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"geo:alarm");
            lock.acquire(Math.max(1000,durationMs+2000));int rate=22050;short[] pcm=new short[rate*2];
            for(int j=0;j<pcm.length;j++){
                double time=j/(double)rate,part=time%0.5;
                double env=Math.min(1,part*80)*Math.min(1,Math.max(0,(0.36-part)*40));
                double f=((int)(time*2)%2==0)?880:1320;
                pcm[j]=(short)(28000*env*(0.75*Math.sin(2*Math.PI*f*time)+0.25*Math.sin(4*Math.PI*f*time)));
            }
            audio=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.length*2).build();
            audio.write(pcm,0,pcm.length);audio.setVolume(State.p(this).getInt("volume",100)/100f);
            audio.setLoopPoints(0,pcm.length,-1);audio.play();
        }catch(Exception e){android.util.Log.e("GeoTimer","Alarm audio",e);}
        if(State.p(this).getBoolean("vibrate",true)){
            try{vibrator=(Vibrator)getSystemService(VIBRATOR_SERVICE);
                vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,400,250,400,950},0));}
            catch(RuntimeException e){android.util.Log.w("GeoTimer","Vibration unavailable",e);}
        }
        h.postDelayed(autoSilence,Math.max(1,durationMs));
    }
    final Runnable autoSilence=()->{silence();store.apply("silence");};
    void silence(){
        h.removeCallbacks(autoSilence);alarming=false;
        if(audio!=null){try{audio.stop();}catch(Exception ignored){}audio.release();audio=null;}
        if(vibrator!=null)vibrator.cancel();
        if(lock!=null&&lock.isHeld())lock.release();
    }
    @Override public void onDestroy(){h.removeCallbacks(tick);overlay.close();silence();super.onDestroy();}
}
