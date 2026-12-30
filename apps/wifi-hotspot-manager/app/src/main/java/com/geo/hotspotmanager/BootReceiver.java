package com.geo.hotspotmanager;
import android.app.*;
import android.content.*;
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))return;
        Data data=Data.get(c);
        if(data.prefs.getBoolean("boot_restore",false)){
            try{HotspotService.command(c,HotspotService.START);return;}catch(Exception ignored){}
        }
        if(!data.prefs.getBoolean("boot_reminder",false)&&!data.prefs.getBoolean("boot_restore",false))return;
        HotspotService.channels(c);
        try{c.getSystemService(NotificationManager.class).notify(43,new Notification.Builder(c,HotspotService.NORMAL).setSmallIcon(R.drawable.ic_hotspot).setContentTitle("Geo Hotspot Manager").setContentText("Tap to restore monitoring and automation after restart.").setContentIntent(HotspotService.open(c)).setAutoCancel(true).build());}catch(Exception ignored){}
    }
}
