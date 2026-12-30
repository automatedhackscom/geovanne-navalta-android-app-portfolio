package com.geo.geoflow;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Private stop-only PendingIntent for the visible session notification. */
public final class ReplyStopReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        MessengerReplies listener=MessengerReplies.instance;
        if(listener!=null)listener.disable("Auto-reply off.");
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        if(manager!=null)manager.cancel(MessengerReplies.STATUS_ID);
    }
}
