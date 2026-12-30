package com.geo.smsautomation;
import android.content.*;
public final class RestoreReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){DispatchReceiver.schedule(c);}
}
