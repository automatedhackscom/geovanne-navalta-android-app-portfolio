package com.geo.smsautomation;
import android.content.Context;
import android.content.SharedPreferences;

final class Preferences {
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("sms_preferences",Context.MODE_PRIVATE);}
    static Pace get(Context c){SharedPreferences p=prefs(c);return new Pace(p.getInt("seconds",60),p.getInt("minute",1),p.getInt("hour",20),p.getInt("day",50),p.getInt("batch",25),p.getBoolean("paused",false),p.getBoolean("motion",true),p.getBoolean("haptic",true));}
    static void save(Context c,Pace p){prefs(c).edit().putInt("seconds",p.seconds).putInt("minute",p.minute).putInt("hour",p.hour).putInt("day",p.day).putInt("batch",p.batch).putBoolean("paused",p.paused).putBoolean("motion",p.motion).putBoolean("haptic",p.haptic).apply();}
}
