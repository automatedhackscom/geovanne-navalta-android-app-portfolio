package com.geo.countdown;
import android.content.*;
import android.util.Log;

public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i) {
        TaskStore store=TaskStore.get(c);
        store.migrateLegacy();
        TaskStore.Task t=store.active();
        if(t!=null && "RUNNING".equals(t.status)){
            // Boot resets elapsed realtime; rebase the saved wall-clock deadline.
            store.apply(Intent.ACTION_TIME_CHANGED.equals(i.getAction())?"clock_change":"rebase");
            TimerService.schedule(c);
            try {
                c.startForegroundService(new Intent(c,TimerService.class).setAction("restore"));
            } catch(RuntimeException e) {
                Log.w("GeoTimer","Background service unavailable; wakeup alarm retained",e);
                if(store.apply("complete")){
                    TimerService.postMissed(c);
                }
            }
        } else if(t!=null && t.alarmUntil>System.currentTimeMillis()){
            try {c.startForegroundService(new Intent(c,TimerService.class).setAction("restore"));}
            catch(RuntimeException e){TimerService.postMissed(c);}
        }
    }
}
