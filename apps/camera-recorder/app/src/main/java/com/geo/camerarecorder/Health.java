package com.geo.camerarecorder;
import android.content.*;import android.os.*;import java.io.File;import java.util.Locale;
final class Health {
    static int battery(Context c){BatteryManager b=c.getSystemService(BatteryManager.class);return b==null?-1:b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);}
    static long free(Context c){File f=Environment.getExternalStorageDirectory();return f.getUsableSpace();}
    static int thermal(Context c){return Build.VERSION.SDK_INT>=29?c.getSystemService(PowerManager.class).getCurrentThermalStatus():-1;}
    static String warning(Context c){int b=battery(c);if(b>=0&&b<=5)return "Critical battery";if(free(c)<150L*1024*1024)return "Low storage";if(thermal(c)>=4)return "Critical thermal load";return null;}
    static String text(Context c){int b=battery(c),t=thermal(c);return String.format(Locale.US,"Battery: %s · Free: %.2f GB · Thermal: %s",b>=0&&b<=100?b+"%":"Unknown",free(c)/1e9,t<0?"Unavailable":t>=4?"Critical":t>=2?"Elevated":"Normal");}
}
