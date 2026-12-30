package com.geo.hotspotmanager;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.io.*;

final class Data {
    private static Data instance;
    final Context context;
    final SharedPreferences prefs;
    private final SharedPreferences db;
    private JSONObject state;
    static final long ONLINE_MS = 30000;
    static final int MAX_MESSAGES = 2000, MAX_CLIENTS=300;
    static synchronized Data get(Context c) {
        if(instance==null) instance=new Data(c.getApplicationContext());
        return instance;
    }
    private Data(Context c) {
        context=c; prefs=c.getSharedPreferences("geo_settings",0); db=c.getSharedPreferences("geo_store",0);
        try { state=new JSONObject(db.getString("state","{}")); } catch(Exception e){state=new JSONObject();}
        for(String k:new String[]{"clients","messages","inbox","replies","rules","schedules","history","templates","profiles","groups","traffic_hours"}) {
            if(state.optJSONArray(k)==null) put(state,k,new JSONArray());
        }
        if(!prefs.contains("pair")) prefs.edit().putString("pair",token()).apply();
        if(!prefs.contains("device_id")) prefs.edit().putString("device_id",token()).apply();
    }
    static void put(JSONObject o,String k,Object v){try{o.put(k,v);}catch(JSONException e){throw new IllegalStateException(e);}}
    static JSONObject obj(Object... kv){JSONObject o=new JSONObject(); for(int i=0;i<kv.length;i+=2)put(o,(String)kv[i],kv[i+1]);return o;}
    static JSONObject copy(JSONObject o){try{return new JSONObject(o.toString());}catch(Exception e){return new JSONObject();}}
    static JSONArray copy(JSONArray a){try{return new JSONArray(a.toString());}catch(Exception e){return new JSONArray();}}
    private JSONArray arr(String k){return state.optJSONArray(k);}
    synchronized JSONArray list(String k){return copy(arr(k));}
    synchronized void save(){db.edit().putString("state",state.toString()).apply();}
    synchronized void add(String k,JSONObject o,int cap) {
        JSONArray a=arr(k);a.put(copy(o));while(a.length()>cap)a.remove(0);save();
    }
    synchronized void remove(String k,String id) {
        JSONArray a=arr(k);for(int i=a.length()-1;i>=0;i--)if(id.equals(a.optJSONObject(i).optString("id")))a.remove(i);save();
    }
    synchronized void clear(String k){put(state,k,new JSONArray());save();}
    static String token(){byte[] r=new byte[24];new SecureRandom().nextBytes(r);return android.util.Base64.encodeToString(r,android.util.Base64.NO_WRAP|android.util.Base64.URL_SAFE|android.util.Base64.NO_PADDING);}
    static boolean same(String a,String b){return a!=null&&b!=null&&MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8),b.getBytes(StandardCharsets.UTF_8));}
    static String limit(String s,int n){if(s==null)return "";return s.length()<=n?s:s.substring(0,n);}
    static JSONObject find(JSONArray a,String id){for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&id.equals(o.optString("id")))return o;}return null;}
    synchronized JSONObject get(String k,String id){JSONObject o=find(arr(k),id);return o==null?null:copy(o);}
    synchronized int online(){int n=0;long now=System.currentTimeMillis();JSONArray a=arr("clients");
        for(int i=0;i<a.length();i++){JSONObject c=a.optJSONObject(i);if(!c.optBoolean("blocked")&&now-c.optLong("last")<ONLINE_MS)n++;}return n;}
    synchronized JSONArray recipients(){JSONArray r=new JSONArray();JSONArray a=arr("clients");for(int i=0;i<a.length();i++){JSONObject c=a.optJSONObject(i);if(!c.optBoolean("blocked"))r.put(c.optString("id"));}return r;}
    synchronized JSONObject join(String pair,String name,String ip,String kind) throws IOException {
        if(!same(pair,prefs.getString("pair","")))throw new IOException("Invalid pairing code");
        if(prefs.getBoolean("closed_pairing",false))throw new IOException("Pairing closed by administrator");
        int max=Math.max(1,Math.min(MAX_CLIENTS,prefs.getInt("max_clients",30)));
        if(arr("clients").length()>=max)throw new IOException("Registration limit reached");
        String id=UUID.randomUUID().toString(), auth=token();
        JSONObject c=obj("id",id,"token",auth,"name",limit(name.trim(),80),"ip",ip,"kind",kind,"last",System.currentTimeMillis(),"blocked",false,"bytes",0L,"quota",0L,"rate",0L);
        arr("clients").put(c);save();event("New receiver paired: "+c.optString("name"));
        HotspotService running=HotspotService.current;if(running!=null)running.adminNotify("New receiver paired: "+c.optString("name"));
        if(prefs.getBoolean("welcome",true)) send("Welcome to Geo Hotspot",prefs.getString("welcome_text","You are connected to the local messaging network."),"normal",true,"",null,new JSONArray().put(id));
        return obj("id",id,"token",auth);
    }
    synchronized JSONObject auth(String id,String key,String ip) throws IOException {
        JSONObject c=find(arr("clients"),id);
        if(c==null||!same(key,c.optString("token"))||c.optBoolean("blocked"))throw new IOException("Pairing not valid or blocked");
        put(c,"last",System.currentTimeMillis());put(c,"ip",ip);save();return copy(c);
    }
    synchronized void clientUpdate(String id,String k,Object v){JSONObject c=find(arr("clients"),id);if(c!=null){put(c,k,v);save();}}
    synchronized JSONObject send(String title,String body,String priority,boolean sound,String url,JSONObject attachment,JSONArray ids) {
        JSONObject receipt=new JSONObject();
        for(int i=0;i<ids.length();i++){String id=ids.optString(i);JSONObject c=find(arr("clients"),id);if(c!=null&&!c.optBoolean("blocked"))put(receipt,id,"queued");}
        JSONObject m=obj("id",UUID.randomUUID().toString(),"title",limit(title,100),"body",limit(body,8000),"priority",priority,"sound",sound,"url",safeUrl(url),"time",System.currentTimeMillis(),"receipts",receipt);
        if(attachment!=null)put(m,"file",copy(attachment));
        JSONArray a=arr("messages"); a.put(m);while(a.length()>MAX_MESSAGES)a.remove(0);save();return copy(m);
    }
    static String safeUrl(String s){if(s!=null&&(s.startsWith("https://")||s.startsWith("http://")))return limit(s,1000);return "";}
    synchronized JSONArray poll(String id) {
        JSONArray out=new JSONArray(), a=arr("messages");
        for(int i=0;i<a.length()&&out.length()<30;i++){
            JSONObject m=a.optJSONObject(i), r=m.optJSONObject("receipts");
            if(r!=null&&"queued".equals(r.optString(id))){JSONObject safe=copy(m);safe.remove("receipts");JSONObject f=safe.optJSONObject("file");if(f!=null)f.remove("path");out.put(safe);}
        }return out;
    }
    synchronized void receipt(String id,String message,String status){
        JSONObject m=find(arr("messages"),message);
        if(m!=null){JSONObject r=m.optJSONObject("receipts");if(r!=null&&r.has(id)){
            String old=r.optString(id);
            if("read".equals(status)||("delivered".equals(status)&&!"read".equals(old)))put(r,id,status);save();
        }}
    }
    synchronized JSONObject authorizedFile(String id,String message) throws IOException {
        JSONObject m=find(arr("messages"),message), c=find(arr("clients"),id);
        if(m==null||c==null||m.optJSONObject("receipts")==null||!m.optJSONObject("receipts").has(id)||m.optJSONObject("file")==null)throw new IOException("File not available");
        JSONObject f=m.optJSONObject("file");long size=f.optLong("size"), used=c.optLong("bytes"), quota=c.optLong("quota");
        if(quota>0&&size>quota-used)throw new IOException("Local file quota exceeded");
        return copy(f);
    }
    synchronized JSONObject reserveFile(String id,String message) throws IOException {
        JSONObject f=authorizedFile(id,message),c=find(arr("clients"),id);
        long used=c.optLong("bytes")+f.optLong("size"), quota=c.optLong("quota");
        put(c,"bytes",used);put(f,"rate",c.optLong("rate"));save();
        if(quota>0&&used>=quota*0.8&&used-f.optLong("size")<quota*0.8)send("File quota warning","You have reserved at least 80% of your local file download allowance.","high",true,"",null,new JSONArray().put(id));
        return f;
    }
    synchronized boolean receive(JSONObject m) {
        if(find(arr("inbox"),m.optString("id"))!=null)return false;
        add("inbox",m,MAX_MESSAGES);return true;
    }
    synchronized void update(String kind,String id,String key,Object value){
        JSONObject o=find(arr(kind),id);if(o!=null){put(o,key,value);save();}
    }
    synchronized void event(String description){add("history",obj("id",UUID.randomUUID().toString(),"time",System.currentTimeMillis(),"event",description),2000);}
    synchronized void traffic(long now,double rx,double tx,long rb,long tb,int level){
        add("history",obj("id",UUID.randomUUID().toString(),"time",now,"rxMbps",rx,"txMbps",tx,"rxBytes",rb,"txBytes",tb,"battery",level,"event","TrafficStats: device-wide"),2000);
        JSONArray hours=arr("traffic_hours"); long hour=now/3600000L*3600000L;
        JSONObject bucket=hours.optJSONObject(hours.length()-1);
        if(bucket==null||bucket.optLong("time")!=hour){bucket=obj("id",Long.toString(hour),"time",hour,"count",0,"rxSum",0d,"txSum",0d);hours.put(bucket);}
        put(bucket,"count",bucket.optLong("count")+1);put(bucket,"rxSum",bucket.optDouble("rxSum",0)+rx);put(bucket,"txSum",bucket.optDouble("txSum",0)+tx);
        while(hours.length()>744)hours.remove(0);save();
    }
    static String csv(String v){return "\""+v.replace("\"","\"\"")+"\"";}
}
