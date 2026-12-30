package com.geo.remotecontrol;

import android.content.Context;
import java.text.DateFormat;
import java.util.Date;

final class History {
    static synchronized void save(Context c,String role,String result){
        android.content.SharedPreferences p=c.getSharedPreferences("session_history",Context.MODE_PRIVATE);
        String record=DateFormat.getDateTimeInstance().format(new Date())+" • "+role+" — "+result;
        String[] old=p.getString("events","").split("\\n");
        StringBuilder all=new StringBuilder(record);
        for(int i=0;i<Math.min(old.length,19);i++)if(!old[i].isEmpty())all.append('\n').append(old[i]);
        p.edit().putString("events",all.toString()).apply();
    }
    static String read(Context c){return c.getSharedPreferences("session_history",Context.MODE_PRIVATE).getString("events","");}
    static void clear(Context c){c.getSharedPreferences("session_history",Context.MODE_PRIVATE).edit().clear().apply();}
}
