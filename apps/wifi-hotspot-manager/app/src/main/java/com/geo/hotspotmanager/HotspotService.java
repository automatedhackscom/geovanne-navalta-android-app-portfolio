package com.geo.hotspotmanager;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.TrafficStats;
import android.net.wifi.*;
import android.os.*;
import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.*;

public class HotspotService extends Service {
    static final String START="geo.start", STOP="geo.stop", LOCAL_ON="geo.local.on", LOCAL_OFF="geo.local.off", SERVER_ON="geo.server.on", SERVER_OFF="geo.server.off", RECEIVER_ON="geo.receiver.on", RECEIVER_OFF="geo.receiver.off", ACK="geo.ack", TETHER_ON="geo.tether.on", TETHER_OFF="geo.tether.off";
    static volatile HotspotService current;
    static final String CONTROL="geo_control", NORMAL="geo_normal", HIGH="geo_high", URGENT="geo_urgent", SILENT="geo_silent";
    final Handler main=new Handler(Looper.getMainLooper());
    final ExecutorService clientWorker=Executors.newSingleThreadExecutor();
    volatile boolean polling=false,receiver=false,localPending=false;
    volatile String ssid="",password="",status="Ready",receiverStatus="Inactive",tetherStatus="Inactive";
    volatile double rxMbps,txMbps,temperature;
    volatile int battery=-1;
    volatile boolean charging=false;
    volatile long rxBytes,txBytes;
    volatile long localSince=0;
    long lastRx=-1,lastTx=-1,lastSample=0,lastHistory=0,lastActive=0,nextShutdown=0;
    WifiManager.LocalOnlyHotspotReservation reservation;
    LocalServer server;
    Data data; WifiManager wifi; ReceiverClient client;
    private Object tetherRequest;
    private final Runnable tick=new Runnable(){@Override public void run(){try{sample();evaluate();poll();}catch(Exception e){status="Monitor: "+e.getMessage();}main.postDelayed(this,3000);}};
    public static void command(Context c,String action){command(c,action,null);}
    public static void command(Context c,String action,String value){
        Intent i=new Intent(c,HotspotService.class).setAction(action);if(value!=null)i.putExtra("value",value);
        c.startForegroundService(i);
    }
    @Override public void onCreate(){
        super.onCreate();current=this;data=Data.get(this);wifi=getApplicationContext().getSystemService(WifiManager.class);client=new ReceiverClient(this);lastActive=System.currentTimeMillis();
        channels(this);startForeground(41,control());main.post(tick);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null)return START_NOT_STICKY;
        String a=intent.getAction(),v=intent.getStringExtra("value");
        if(a==null)return START_NOT_STICKY;
        switch(a){
            case STOP:stopSelf();break;
            case LOCAL_ON:localOn();break;
            case LOCAL_OFF:localOff();break;
            case SERVER_ON:serverOn(v);break;
            case SERVER_OFF:serverOff();break;
            case RECEIVER_ON:receiver=true;receiverStatus="Connecting";break;
            case RECEIVER_OFF:receiver=false;receiverStatus="Inactive";break;
            case ACK:if(v!=null)clientWorker.execute(()->ack(v));break;
            case TETHER_ON:tetherOn();break;
            case TETHER_OFF:tetherOff();break;
        }return START_NOT_STICKY;
    }
    @Override public IBinder onBind(Intent i){return null;}
    void sample(){
        Intent batt=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(batt!=null){int level=batt.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=batt.getIntExtra(BatteryManager.EXTRA_SCALE,100);battery=level<0?-1:level*100/Math.max(scale,1);temperature=batt.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,0)/10.0;charging=batt.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;}
        long now=SystemClock.elapsedRealtime(),rx=TrafficStats.getTotalRxBytes(),tx=TrafficStats.getTotalTxBytes();
        if(lastSample>0&&now>lastSample&&lastRx>=0&&lastTx>=0&&rx>=lastRx&&tx>=lastTx){rxMbps=(rx-lastRx)*8.0/(now-lastSample)/1000;txMbps=(tx-lastTx)*8.0/(now-lastSample)/1000;}
        lastRx=rx;lastTx=tx;lastSample=now;rxBytes=rx;txBytes=tx;
        if(System.currentTimeMillis()-lastHistory>60000){lastHistory=System.currentTimeMillis();data.traffic(lastHistory,rxMbps,txMbps,rx,tx,battery);}
    }
    void localOn(){
        if(reservation!=null||localPending)return;
        localPending=true;status="Starting local hotspot…";
        try{
            wifi.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback(){
                @Override public void onStarted(WifiManager.LocalOnlyHotspotReservation r){
                    if(!localPending){r.close();return;}
                    reservation=r;localPending=false;localSince=System.currentTimeMillis();lastActive=localSince;
                    if(Build.VERSION.SDK_INT>=30){SoftApConfiguration c=r.getSoftApConfiguration();ssid=c.getSsid();password=c.getPassphrase();}else{WifiConfiguration c=r.getWifiConfiguration();ssid=c.SSID;password=c.preSharedKey;}
                    if(ssid==null)ssid="";if(password==null)password="";if(Build.VERSION.SDK_INT<30){ssid=unquote(ssid);password=unquote(password);}
                    status="Local-only hotspot active (no Internet)";data.event(status);
                }
                @Override public void onStopped(){reservation=null;localPending=false;ssid="";password="";localSince=0;status="Local hotspot stopped by system";data.event(status);}
                @Override public void onFailed(int reason){localPending=false;status="Hotspot failed, Android code "+reason;data.event(status);}
            },main);
        }catch(Exception e){localPending=false;status="Hotspot unavailable: "+e.getMessage();}
    }
    static String unquote(String s){return s.length()>=2&&s.startsWith("\"")&&s.endsWith("\"")?s.substring(1,s.length()-1):s;}
    void localOff(){
        localPending=false;
        if(reservation!=null){reservation.close();reservation=null;}
        localSince=0;ssid="";password="";status="App local hotspot stopped";data.event(status);
    }
    void serverOn(String ip){
        if(ip==null)return;serverOff();
        try{server=new LocalServer(this,ip);lastActive=System.currentTimeMillis();status="Message server: http://"+ip+":"+LocalServer.PORT;data.event("Host messaging started");}
        catch(Exception e){status="Server failed: "+e.getMessage();}
    }
    void serverOff(){if(server!=null){server.close();server=null;data.event("Host messaging stopped");}status="Host messaging stopped";}
    void poll(){
        if(!receiver||polling)return;polling=true;
        clientWorker.execute(()->{try{
            JSONArray a=client.poll();receiverStatus="Connected • "+java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
            for(int i=0;i<a.length();i++){JSONObject m=a.getJSONObject(i);boolean fresh=data.receive(m);if(fresh)notifyMessage(m);client.receipt(m.getString("id"),"delivered");}
        }catch(Exception e){receiverStatus="Offline / "+Data.limit(e.getMessage(),100);}finally{polling=false;}});
    }
    void ack(String id){
        try{client.receipt(id,"read");data.update("inbox",id,"ack",true);}catch(Exception e){receiverStatus="Acknowledgement failed: "+e.getMessage();}
    }
    void evaluate(){
        long now=System.currentTimeMillis();
        if(data.online()>0)lastActive=now;
        if(nextShutdown>0&&now>=nextShutdown){nextShutdown=0;localOff();}
        JSONArray rules=data.list("rules");
        for(int i=0;i<rules.length();i++){
            JSONObject r=rules.optJSONObject(i);if(!r.optBoolean("enabled",true))continue;
            long last=r.optLong("last"),cool=Math.max(1,r.optLong("cooldown",1))*60000L;
            boolean match=condition(r.optString("condition"),r.optString("value"),now);
            String mode=r.optString("operator","NONE");
            if(!"NONE".equals(mode)){boolean second=condition(r.optString("condition2"),r.optString("value2"),now);match="AND".equals(mode)?match&&second:match||second;}
            if(!match){if(r.optBoolean("latched"))data.update("rules",r.optString("id"),"latched",false);continue;}
            if(r.optBoolean("latched")||now-last<cool)continue;
            data.update("rules",r.optString("id"),"last",now);data.update("rules",r.optString("id"),"latched",true);
            switch(r.optString("action")){
                case "Start local hotspot":localOn();break;
                case "Stop local hotspot":localOff();break;
                case "Warn then stop local hotspot":
                    data.send("Hotspot shutdown warning","Local-only hotspot will close in 60 seconds.","high",true,"",null,data.recipients());nextShutdown=now+60000;break;
                case "Rotate pairing code":data.prefs.edit().putString("pair",Data.token()).apply();break;
                case "Broadcast message":data.send("Geo Automation",r.optString("message","Automation triggered"),"normal",true,"",null,data.recipients());break;
                case "Notify host":adminNotify(r.optString("message","Automation condition met"));break;
            }data.event("Automation: "+r.optString("action"));
        }
        JSONArray schedules=data.list("schedules");
        for(int i=0;i<schedules.length();i++){
            JSONObject s=schedules.optJSONObject(i);long due=s.optLong("due");
            if(due<=0||now<due||!s.optBoolean("enabled",true))continue;
            JSONArray ids=s.optBoolean("all")?data.recipients():s.optJSONArray("ids");if(ids==null)ids=new JSONArray();
            data.send(s.optString("title"),s.optString("body"),s.optString("priority"),s.optBoolean("sound",true),s.optString("url"),s.optJSONObject("file"),ids);
            long recur=s.optLong("repeat");if(recur>0)data.update("schedules",s.optString("id"),"due",now+recur*60000L);else data.remove("schedules",s.optString("id"));
        }
        boolean protection=data.prefs.getBoolean("protection",false);
        if(protection&&(reservation!=null||localPending)&&(battery>=0&&battery<=data.prefs.getInt("battery_limit",20)||temperature>=data.prefs.getInt("temp_limit",43))){
            localOff();adminNotify("Local-only hotspot stopped by battery protection.");
        }
    }
    boolean condition(String name,String value,long now){
        try{switch(name){
            case "Battery at or below %":return battery>=0&&battery<=Integer.parseInt(value);
            case "Battery temperature at or above °C":return temperature>=Double.parseDouble(value);
            case "Charger connected":return charging;
            case "Charger disconnected":return !charging;
            case "No paired clients for minutes":return server!=null&&data.online()==0&&now-lastActive>=Long.parseLong(value)*60000;
            case "Daily time (HH:mm)":return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")).equals(value.trim());
            case "Paired clients at or above":return data.online()>=Integer.parseInt(value);
            case "Device traffic above Mbps":return rxMbps+txMbps>=Double.parseDouble(value);
        }}catch(Exception ignored){}return false;
    }
    void tetherOn(){
        if(Build.VERSION.SDK_INT<36||checkSelfPermission("android.permission.TETHER_PRIVILEGED")!=PackageManager.PERMISSION_GRANTED){tetherStatus="Requires Android 16 and system-granted TETHER_PRIVILEGED";return;}
        try{tetherRequest=TetherApi.start(this);}catch(Exception e){tetherStatus="Tether request failed: "+e.getMessage();}
    }
    void tetherOff(){
        if(Build.VERSION.SDK_INT>=36&&tetherRequest!=null)try{TetherApi.stop(this,tetherRequest);}catch(Exception e){tetherStatus="Tether stop failed: "+e.getMessage();}
    }
    static class TetherApi{
        static Object start(HotspotService s){
            android.net.TetheringManager manager=s.getSystemService(android.net.TetheringManager.class);
            android.net.TetheringManager.TetheringRequest r=new android.net.TetheringManager.TetheringRequest.Builder(android.net.TetheringManager.TETHERING_WIFI).build();
            manager.startTethering(r,s.getMainExecutor(),new android.net.TetheringManager.StartTetheringCallback(){
                public void onTetheringStarted(){s.tetherStatus="Internet tethering started for this request";}
                public void onTetheringFailed(int e){s.tetherStatus="Tethering denied / error "+e;s.tetherRequest=null;}
            });return r;
        }
        static void stop(HotspotService s,Object r){
            s.getSystemService(android.net.TetheringManager.class).stopTethering((android.net.TetheringManager.TetheringRequest)r,s.getMainExecutor(),new android.net.TetheringManager.StopTetheringCallback(){
                public void onStopTetheringSucceeded(){s.tetherStatus="Internet tethering request stopped";s.tetherRequest=null;}
                public void onStopTetheringFailed(int e){s.tetherStatus="Tether stop error "+e;}
            });
        }
    }
    static void channels(Context c){
        NotificationManager n=c.getSystemService(NotificationManager.class);
        n.createNotificationChannel(new NotificationChannel(CONTROL,"Geo background monitor",NotificationManager.IMPORTANCE_LOW));
        n.createNotificationChannel(new NotificationChannel(NORMAL,"Normal messages",NotificationManager.IMPORTANCE_DEFAULT));
        n.createNotificationChannel(new NotificationChannel(HIGH,"High priority messages",NotificationManager.IMPORTANCE_HIGH));
        n.createNotificationChannel(new NotificationChannel(URGENT,"Urgent announcements",NotificationManager.IMPORTANCE_HIGH));
        NotificationChannel silent=new NotificationChannel(SILENT,"Silent messages",NotificationManager.IMPORTANCE_LOW);silent.setSound(null,null);n.createNotificationChannel(silent);
    }
    static PendingIntent open(Context c){return PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    Notification control(){
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,HotspotService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CONTROL).setSmallIcon(R.drawable.ic_hotspot).setContentTitle("Geo Hotspot Manager").setContentText("Local network monitoring is active").setOngoing(true).setContentIntent(open(this)).addAction(new Notification.Action.Builder(null,"Stop service",stop).build()).build();
    }
    void notifyMessage(JSONObject m){
        String p=m.optString("priority"),channel=!m.optBoolean("sound",true)?SILENT:"urgent".equals(p)?URGENT:"high".equals(p)?HIGH:NORMAL;
        int id=m.optString("id").hashCode()&0x7fffffff;
        PendingIntent ack=PendingIntent.getForegroundService(this,id,new Intent(this,HotspotService.class).setAction(ACK).putExtra("value",m.optString("id")),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,channel).setSmallIcon(R.drawable.ic_hotspot).setContentTitle(m.optString("title")).setContentText(m.optString("body")).setStyle(new Notification.BigTextStyle().bigText(m.optString("body"))).setContentIntent(open(this)).setAutoCancel(true).addAction(new Notification.Action.Builder(null,"Acknowledge",ack).build()).build();
        try{getSystemService(NotificationManager.class).notify(id,n);}catch(Exception ignored){}
    }
    void adminNotify(String msg){try{getSystemService(NotificationManager.class).notify(42,new Notification.Builder(this,HIGH).setSmallIcon(R.drawable.ic_hotspot).setContentTitle("Geo automation").setContentText(msg).setContentIntent(open(this)).setAutoCancel(true).build());}catch(Exception ignored){}}
    @Override public void onDestroy(){main.removeCallbacksAndMessages(null);receiver=false;serverOff();localOff();tetherOff();clientWorker.shutdownNow();current=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
