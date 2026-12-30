package com.geo.smartflashlight;

import android.content.Context;
import android.content.SharedPreferences;

final class SettingsStore {
    private static final String NAME="geo_light_settings";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences(NAME,Context.MODE_PRIVATE);}
    static Engine.Config load(Context context){
        SharedPreferences p=prefs(context);
        Engine.Config c=new Engine.Config();
        c.mode=Engine.clamp(p.getInt("mode",0),0,Engine.MODES.length-1);
        c.low=Engine.clamp(p.getInt("low",10),0,10000);
        c.high=Engine.clamp(p.getInt("high",80),c.low+1,20000);
        c.enterDelay=Engine.clamp(p.getInt("enter",3),1,300);
        c.exitDelay=Engine.clamp(p.getInt("exit",5),1,300);
        c.start=Engine.clamp(p.getInt("start",1080),0,1439);
        c.end=Engine.clamp(p.getInt("end",360),0,1439);
        c.onSeconds=Engine.clamp(p.getInt("blinkOn",2),1,3600);
        c.offSeconds=Engine.clamp(p.getInt("blinkOff",2),1,3600);
        c.motionSeconds=Engine.clamp(p.getInt("motion",20),1,3600);
        c.brightness=Engine.clamp(p.getInt("brightness",80),1,100);
        c.minimumBattery=Engine.clamp(p.getInt("battery",15),5,95);
        c.shakeSensitivity=Engine.clamp(p.getInt("shake",18),12,35);
        c.timerSeconds=Math.max(0,Math.min(31536000L,p.getLong("timer",0)));
        c.keepAwake=p.getBoolean("awake",true);
        c.resumeReminder=p.getBoolean("boot",true);
        String raw=p.getString("rules","");
        for(String s:raw.split(";")) if(!s.isEmpty())try{c.rules.add(Engine.Rule.decode(s));}catch(RuntimeException ignored){}
        return c;
    }
    static void save(Context context,Engine.Config c) {
        StringBuilder rules=new StringBuilder();
        for(Engine.Rule r:c.rules)rules.append(r.encode()).append(';');
        prefs(context).edit().putInt("mode",c.mode).putInt("low",c.low).putInt("high",c.high)
            .putInt("enter",c.enterDelay).putInt("exit",c.exitDelay).putInt("start",c.start).putInt("end",c.end)
            .putInt("blinkOn",c.onSeconds).putInt("blinkOff",c.offSeconds).putInt("motion",c.motionSeconds)
            .putInt("brightness",c.brightness).putInt("battery",c.minimumBattery).putInt("shake",c.shakeSensitivity)
            .putLong("timer",c.timerSeconds).putBoolean("awake",c.keepAwake)
            .putBoolean("boot",c.resumeReminder).putString("rules",rules.toString()).apply();
    }
}
