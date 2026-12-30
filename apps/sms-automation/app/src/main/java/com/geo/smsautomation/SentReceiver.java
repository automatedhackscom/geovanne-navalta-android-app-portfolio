package com.geo.smsautomation;
import android.content.*;
public final class SentReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){long id=i.getLongExtra("id",-1);int idx=i.getIntExtra("idx",-1);if(id>0&&idx>=0)Store.get(c).callback(id,idx,getResultCode());DispatchReceiver.schedule(c);}
}
