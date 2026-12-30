package com.geo.autocaller;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.telecom.*;
import java.util.*;

public class GeoInCallService extends InCallService {
    private final CallEngine e=CallEngine.I;
    private final Map<Call,Call.Callback> callbacks=new HashMap<>();
    private NotificationManager nm;
    @Override public void onCreate() {
        super.onCreate(); e.init(this); e.service=this; nm=getSystemService(NotificationManager.class);
        NotificationChannel incoming=new NotificationChannel("incoming","Incoming calls",NotificationManager.IMPORTANCE_HIGH);
        incoming.setSound(null,null); incoming.enableVibration(false);
        nm.createNotificationChannel(incoming);
        nm.createNotificationChannel(new NotificationChannel("ongoing","Ongoing calls",NotificationManager.IMPORTANCE_LOW));
    }
    @Override public void onCallAdded(Call c) {
        super.onCallAdded(c);
        Call.Callback cb=new Call.Callback() {
            @Override public void onStateChanged(Call call,int state) { e.onState(call); notifyCall(call); }
            @Override public void onDetailsChanged(Call call,Call.Details details) { e.changed(); notifyCall(call); }
        };
        callbacks.put(c,cb); c.registerCallback(cb,e.h); e.onAdded(c); notifyCall(c);
    }
    @Override public void onCallRemoved(Call c) {
        Call.Callback cb=callbacks.remove(c); if(cb!=null)c.unregisterCallback(cb);
        Integer id=e.calls.get(c); if(id!=null)nm.cancel(id);
        e.onRemoved(c); super.onCallRemoved(c);
    }
    @Override public void onBringToForeground(boolean showDialpad) {
        Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Call primary=e.primary();Integer id=primary==null?null:e.calls.get(primary);if(id!=null)i.putExtra("call_id",id);
        if(showDialpad)i.putExtra("show_keypad",true);
        startActivity(i);
    }
    @Override public void onCallAudioStateChanged(CallAudioState state) { super.onCallAudioStateChanged(state); e.changed(); }
    @Override public void onDestroy() {
        for(Map.Entry<Call,Call.Callback> item:callbacks.entrySet()) { item.getKey().unregisterCallback(item.getValue()); Integer id=e.calls.get(item.getKey());if(id!=null)nm.cancel(id); }
        callbacks.clear(); e.calls.clear(); if(e.service==this){e.service=null; if(e.tracked!=null || (e.pending!=null && e.running))e.stop("Phone service stopped; automation cancelled"); else e.changed();}
        super.onDestroy();
    }
    private PendingIntent open(int id) {
        Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("call_id",id);
        return PendingIntent.getActivity(this,id,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private void notifyCall(Call c) {
        Integer id=e.calls.get(c); if(id==null)return;
        int state=c.getState(); if(state==Call.STATE_DISCONNECTED){nm.cancel(id);return;}
        boolean ringing=state==Call.STATE_RINGING;
        // Notification opens the real call UI; no exported component accepts call-control commands.
        Notification.Builder b=new Notification.Builder(this,ringing?"incoming":"ongoing")
            .setSmallIcon(R.drawable.ic_phone).setContentTitle(CallEngine.state(c)).setContentText(CallEngine.number(c))
            .setCategory(Notification.CATEGORY_CALL).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open(id));
        if(ringing && (Build.VERSION.SDK_INT<34 || nm.canUseFullScreenIntent())) b.setFullScreenIntent(open(id),true);
        b.addAction(new Notification.Action.Builder(null,ringing?"Open to answer / decline":"Open call controls",open(id)).build());
        try {nm.notify(id,b.build());} catch(SecurityException ignored){}
    }
}
