package com.geo.smartflashlight;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;

/** Camera foreground services must not be automatically launched from boot on new Android versions. */
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))return;
        if(!SettingsStore.prefs(c).getBoolean("armed",false) || !SettingsStore.load(c).resumeReminder)return;
        if(Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        LightService.createChannel(c);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,LightService.CHANNEL):new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_notice).setContentTitle("Resume flashlight automation")
          .setContentText("Open Geo Smart Flashlight and tap Start to resume safely.")
          .setContentIntent(LightService.openApp(c)).setAutoCancel(true);
        ((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(411,b.build());
    }
}
