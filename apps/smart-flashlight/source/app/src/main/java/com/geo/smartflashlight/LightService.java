package com.geo.smartflashlight;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.*;
import android.os.*;
import java.util.Calendar;

/** A user-started, visible foreground service. No camera frames are captured. */
public final class LightService extends Service implements SensorEventListener {
    static final String START="com.geo.smartflashlight.START";
    static final String STOP="com.geo.smartflashlight.STOP";
    static final String CHANNEL="geo_flashlight_active";
    static final int NOTIFICATION=410;
    static final class State {
        final boolean running, lit, available;
        final float lux;
        final int battery, mode;
        final long remaining;
        final String message;
        State(boolean running,boolean lit,boolean available,float lux,int battery,int mode,long remaining,String message){
            this.running=running;this.lit=lit;this.available=available;this.lux=lux;
            this.battery=battery;this.mode=mode;this.remaining=remaining;this.message=message;
        }
    }
    static volatile State state=new State(false,false,true,Float.NaN,-1,0,-1,"Ready to start");
    private final Handler h=new Handler(Looper.getMainLooper());
    private Engine.Config config;
    private Engine engine;
    private TorchHardware torch;
    private PowerManager power;
    private PowerManager.WakeLock lock;
    private SensorManager sensors;
    private boolean running,registeredBattery,hasAccel,sampledAccel;
    private float lux=Float.NaN,temp=Float.NaN,lastX,lastY,lastZ;
    private int battery=-1;
    private long lastAttempt=-10000,lastHealth=-10000,lastNotice=-10000;
    private String error="", noticeSignature="";
    private final BroadcastReceiver batteryReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){if(Intent.ACTION_BATTERY_CHANGED.equals(i.getAction()))readBattery(i);}
    };
    private void readBattery(Intent i){
        if(i==null)return;
        int level=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=i.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
        if(level>=0 && scale>0)battery=Math.round(level*100f/scale);
        int t=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
        if(t!=Integer.MIN_VALUE)temp=t/10f;
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();
        power=(PowerManager)getSystemService(POWER_SERVICE);
        sensors=(SensorManager)getSystemService(SENSOR_SERVICE);
        createChannel(this);
    }
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i==null || STOP.equals(i.getAction())){
            stopSession("Stopped by user",true);return START_NOT_STICKY;
        }
        if(!START.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        if(running)return START_NOT_STICKY;
        config=SettingsStore.load(this);
        try{
            Notification n=notification("Preparing lighting automation");
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTIFICATION,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
            else startForeground(NOTIFICATION,n);
        }catch(RuntimeException e){
            stopSession("Android blocked background start. Open the app and retry.",true);return START_NOT_STICKY;
        }
        torch=new TorchHardware(this);
        if(!torch.supports()){stopSession("No accessible flashlight found",true);return START_NOT_STICKY;}
        if(config.mode==Engine.COUNTDOWN && config.timerSeconds<=0){stopSession("Set a countdown duration first",true);return START_NOT_STICKY;}
        try{
            torch.monitor(h,(available,on)->{if(running)publish(error.isEmpty()?message():error);});
            // Register only sensors that the selected automation requires.
            if(config.needsLight()){
                Sensor sensor=sensors==null?null:sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
                if(sensor==null || !sensors.registerListener(this,sensor,SensorManager.SENSOR_DELAY_NORMAL)){
                    stopSession("Ambient light sensor not available",true);return START_NOT_STICKY;
                }
            }
            if(config.needsMotion()){
                Sensor sensor=sensors==null?null:sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                hasAccel=sensor!=null && sensors.registerListener(this,sensor,SensorManager.SENSOR_DELAY_GAME);
                if(!hasAccel){stopSession("Accelerometer is not available",true);return START_NOT_STICKY;}
            }
            IntentFilter filter=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent sticky;
            if(Build.VERSION.SDK_INT>=33)sticky=registerReceiver(batteryReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
            else sticky=registerReceiver(batteryReceiver,filter);
            registeredBattery=true;readBattery(sticky);
            if(config.keepAwake && power!=null){
                lock=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"GeoSmartFlashlight:Automation");
                lock.setReferenceCounted(false);lock.acquire();
            }
            engine=new Engine(config,SystemClock.elapsedRealtime());
            running=true;
            SettingsStore.prefs(this).edit().putBoolean("armed",true).apply();
            publish("Automation running");
            h.post(loop);
        }catch(RuntimeException e){
            stopSession("Unable to start: "+e.getClass().getSimpleName(),true);
        }
        return START_NOT_STICKY;
    }
    private final Runnable loop=new Runnable(){
        @Override public void run(){
            if(!running)return;
            long now=SystemClock.elapsedRealtime();
            if(now-lastHealth>=1000){
                lastHealth=now;
                if(battery>=0 && battery<config.minimumBattery){
                    stopSession("Battery protection: charge your device before restarting",true);return;
                }
                boolean hot=!Float.isNaN(temp) && temp>=48f;
                if(Build.VERSION.SDK_INT>=29 && power!=null)hot|=power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE;
                if(hot){stopSession("Thermal protection: allow the device to cool",true);return;}
            }
            if(engine.expired(now)){stopSession("Countdown complete · flashlight stopped",true);return;}
            Calendar cal=Calendar.getInstance();
            int minute=cal.get(Calendar.HOUR_OF_DAY)*60+cal.get(Calendar.MINUTE);
            boolean want=engine.desired(now,minute,battery<0?100:battery);
            if(torch.available && ((want&&(!torch.owned||!torch.on)) || (!want&&torch.owned)) && now-lastAttempt>=180){
                // A busy camera can temporarily block the torch. Retry at a conservative rate.
                if(error.isEmpty() || now-lastAttempt>=2000){
                    lastAttempt=now;
                    try{torch.set(want,config.brightness);error="";}
                    catch(Exception e){error="Flashlight busy or blocked; retrying";}
                }
            }
            if(!want && !torch.owned)error="";
            if(!torch.available)error="Camera/flashlight temporarily unavailable";
            else if("Camera/flashlight temporarily unavailable".equals(error))error="";
            String detail=error.isEmpty()?message():error;
            publish(detail);
            if(now-lastNotice>=1000){
                lastNotice=now;
                String signature=detail+"|"+(torch.on?"ON":"OFF")+"|"+engine.remaining(now);
                if(!signature.equals(noticeSignature)){
                    noticeSignature=signature;
                    ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION,notification(engine.remaining(now)>=0 ? detail+" · "+engine.remaining(now)+"s left" : detail));
                }
            }
            h.postDelayed(this,200);
        }
    };
    private String message(){
        if(config.needsLight() && !engine.hasLight())return "Waiting for ambient light sensor";
        if(torch.owned&&torch.on)return "Flashlight on · "+Engine.MODES[config.mode];
        return "Monitoring · "+Engine.MODES[config.mode];
    }
    private void publish(String message){
        state=new State(running,torch!=null&&torch.owned&&torch.on,torch!=null&&torch.available,
            lux,battery,config==null?0:config.mode,engine==null?-1:engine.remaining(SystemClock.elapsedRealtime()),message);
    }
    @Override public void onSensorChanged(SensorEvent e){
        if(!running||engine==null)return;
        long now=SystemClock.elapsedRealtime();
        if(e.sensor.getType()==Sensor.TYPE_LIGHT){
            if(e.values.length>0 && !Float.isNaN(e.values[0]) && e.values[0]>=0){lux=e.values[0];engine.light(lux,now);}
        }else if(e.sensor.getType()==Sensor.TYPE_ACCELEROMETER && e.values.length>=3){
            float x=e.values[0],y=e.values[1],z=e.values[2];
            float mag=(float)Math.sqrt(x*x+y*y+z*z);
            float delta=sampledAccel?(float)Math.sqrt((x-lastX)*(x-lastX)+(y-lastY)*(y-lastY)+(z-lastZ)*(z-lastZ)):0;
            lastX=x;lastY=y;lastZ=z;sampledAccel=true;engine.motion(mag,delta,now);
        }
    }
    @Override public void onAccuracyChanged(Sensor s,int a){}
    private void stopSession(String reason,boolean clearArmed){
        running=false;h.removeCallbacksAndMessages(null);
        if(sensors!=null)sensors.unregisterListener(this);
        if(registeredBattery){try{unregisterReceiver(batteryReceiver);}catch(RuntimeException ignored){}registeredBattery=false;}
        if(torch!=null){if(!torch.close())reason="Torch OFF could not be confirmed. Check system Quick Settings.";torch=null;}
        if(lock!=null){if(lock.isHeld())lock.release();lock=null;}
        if(clearArmed)SettingsStore.prefs(this).edit().putBoolean("armed",false).apply();
        state=new State(false,false,true,lux,battery,config==null?0:config.mode,-1,reason);
        if(Build.VERSION.SDK_INT>=24)stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        stopSelf();
    }
    @Override public void onDestroy(){
        if(running)stopSession("Service ended · reopen the app to resume",false);
        super.onDestroy();
    }
    static void createChannel(Context c){
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Flashlight automation",NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shows active automation and a stop action.");
            ((NotificationManager)c.getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }
    static PendingIntent openApp(Context c){
        Intent i=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c,41,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification notification(String detail){
        PendingIntent stop=PendingIntent.getService(this,42,new Intent(this,LightService.class).setAction(STOP),
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_notice).setContentTitle("Geo Smart Flashlight")
            .setContentText(detail).setContentIntent(openApp(this)).setOngoing(true).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(new Notification.Action.Builder(R.drawable.ic_notice,"Stop automation",stop).build());
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }
}
