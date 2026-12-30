package com.geo.smsautomation;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.telephony.SmsManager;
import java.util.ArrayList;

public final class DispatchReceiver extends BroadcastReceiver {
    static boolean exact(Context c){return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();}
    static boolean smsAllowed(Context c){return c.checkSelfPermission(Manifest.permission.SEND_SMS)==PackageManager.PERMISSION_GRANTED;}
    static void schedule(Context c){
        AlarmManager am=c.getSystemService(AlarmManager.class);
        PendingIntent pi=PendingIntent.getBroadcast(c,100,new Intent(c,DispatchReceiver.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        if(!smsAllowed(c))return;
        Store db=Store.get(c);long now=System.currentTimeMillis();db.expire(now);long due=db.nextDue(now);
        if(due==0)return;
        long at=Math.max(now+1000,due);
        try {if(exact(c))am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);}
        catch(SecurityException e){am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi);}
    }
    @Override public void onReceive(Context c,Intent intent){
        Store db=Store.get(c);long now=System.currentTimeMillis();db.expire(now);
        try {
            if(!smsAllowed(c))return;
            Store.Item item=db.eligible(now);if(item==null)return;
            if(db.blocked(item.number)){db.fail(item.id,"Blocked recipient");return;}
            try {
                SmsManager sms=Build.VERSION.SDK_INT>=31?c.getSystemService(SmsManager.class):SmsManager.getDefault();
                if(sms==null)throw new IllegalStateException("SMS service unavailable");
                ArrayList<String> parts=sms.divideMessage(item.body);
                if(parts.isEmpty()||parts.size()>Rules.MAX_PARTS){db.fail(item.id,"Message exceeds segment limit");return;}
                if(!db.claim(item.id,parts.size(),now))return;
                ArrayList<PendingIntent> sent=new ArrayList<>();
                for(int i=0;i<parts.size();i++){
                    Intent callback=new Intent(c,SentReceiver.class).setData(Uri.parse("geo-sms://sent/"+item.id+"/"+i)).putExtra("id",item.id).putExtra("idx",i);
                    sent.add(PendingIntent.getBroadcast(c,0,callback,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
                }
                if(parts.size()==1)sms.sendTextMessage(item.number,null,parts.get(0),sent.get(0),null);
                else sms.sendMultipartTextMessage(item.number,null,parts,sent,null);
            }catch(RuntimeException e){db.fail(item.id,"SMS submission error: "+e.getClass().getSimpleName());}
        } finally {schedule(c);}
    }
}
