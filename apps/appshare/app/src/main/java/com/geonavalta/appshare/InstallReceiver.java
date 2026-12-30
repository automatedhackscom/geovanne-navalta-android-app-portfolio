package com.geonavalta.appshare;

import android.app.*;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

public final class InstallReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent in){
        int status=in.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent confirm;
            if(Build.VERSION.SDK_INT>=33)confirm=in.getParcelableExtra(Intent.EXTRA_INTENT,Intent.class);
            else confirm=in.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirm==null)return;
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if(MainActivity.visible){
                try{c.startActivity(confirm);return;}catch(Exception ignored){}
            }
            PendingIntent action=PendingIntent.getActivity(c,in.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,0),confirm,
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            NotificationManager nm=c.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("install","Installation",NotificationManager.IMPORTANCE_HIGH));
            try{nm.notify(52,new Notification.Builder(c,"install").setSmallIcon(R.drawable.ic_transfer)
                .setContentTitle("Confirm app installation").setContentText("Tap to review Android's installer")
                .setContentIntent(action).setAutoCancel(true).build());}catch(Exception ignored){}
            return;
        }
        String detail=status==PackageInstaller.STATUS_SUCCESS?"Installation successful":
            "Installation not completed: "+in.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        MainActivity.record(c,detail);
        Toast.makeText(c,detail,Toast.LENGTH_LONG).show();
    }
}
