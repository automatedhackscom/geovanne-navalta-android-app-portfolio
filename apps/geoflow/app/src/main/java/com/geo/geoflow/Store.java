package com.geo.geoflow;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

final class Store {
    private final SharedPreferences prefs;
    Store(Context c){prefs=c.getSharedPreferences("geoflow.v1",Context.MODE_PRIVATE);}

    ArrayList<Routine> routines(){
        ArrayList<Routine> list=new ArrayList<>();
        if(!prefs.contains("routines")){
            list.add(Routine.demo());list.add(Routine.facebook(false));save(list);return list;
        }
        String raw=prefs.getString("routines","[]");
        boolean bad=false;
        try{
            JSONArray data=new JSONArray(raw);
            for(int i=0;i<data.length();i++){
                try{list.add(Codec.decode(data.getJSONObject(i),false));}
                catch(JSONException | IllegalArgumentException ex){bad=true;}
            }
        }catch(JSONException e){bad=true;}
        if(bad){
            if(!prefs.contains("recovery"))prefs.edit().putString("recovery",raw).apply();
            status("May routine na hindi mabasa. Naka-save ang orihinal sa lokal na recovery.");
        }
        return list;
    }
    void save(List<Routine> list){
        try{
            JSONArray data=new JSONArray();
            for(Routine r:list)data.put(Codec.encode(r));
            prefs.edit().putString("routines",data.toString()).apply();
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
    // All drafts arrive from the in-process overlay, never from intent extras.
    void picked(Routine source,int index,boolean inserting,boolean batch,List<Routine.Step> steps){
        try{
            JSONArray data=new JSONArray();
            for(Routine.Step s:steps)data.put(Codec.step(s));
            prefs.edit().putString("pick",new JSONObject().put("id",source.id).put("index",index)
                    .put("insert",inserting).put("batch",batch).put("steps",data)
                    .put("snapshot",Codec.encode(source).toString()).toString()).apply();
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
    static final class Pick {
        final String id,snapshot;
        final int index;
        final boolean insert,batch;
        final ArrayList<Routine.Step> steps=new ArrayList<>();
        Pick(JSONObject o) throws JSONException{
            id=o.getString("id"); index=o.getInt("index");
            insert=o.optBoolean("insert",false);batch=o.optBoolean("batch",false);
            snapshot=o.optString("snapshot","");
            if(o.has("step"))steps.add(Codec.readStep(o.getJSONObject("step")));
            else{
                JSONArray a=o.getJSONArray("steps");
                for(int i=0;i<a.length();i++)steps.add(Codec.readStep(a.getJSONObject(i)));
            }
        }
        boolean valid(Routine r){
            if(r==null || steps.isEmpty() || index<1 || index>r.steps.size())return false;
            if((batch || insert || index==r.steps.size()) && steps.size()+r.steps.size()>Routine.MAX_STEPS)return false;
            try{return snapshot.isEmpty() || snapshot.equals(Codec.encode(r).toString());}
            catch(JSONException ex){return false;}
        }
    }
    Pick popPick(){
        String json=prefs.getString("pick",null);
        if(json==null)return null;
        prefs.edit().remove("pick").apply();
        try{return new Pick(new JSONObject(json));}
        catch(JSONException | IllegalArgumentException ex){return null;}
    }
    void status(String value){prefs.edit().putString("last",value).apply();}
    String status(){return prefs.getString("last","");}

    JSONArray history(){
        try{return new JSONArray(prefs.getString("history","[]"));}
        catch(JSONException bad){return new JSONArray();}
    }
    void record(Routine r,String message,boolean success,String progress,long ms){
        recordEntry(r.id,r.name,message,success,progress,ms);
    }
    void recordSocial(String name,String message,boolean success,String progress,long ms){
        prefs.edit().putString("social.last",name+" · "+message+" · "+progress).apply();
        recordEntry("social",name,message,success,progress,ms);
    }
    String socialStatus(){return prefs.getString("social.last","");}
    private void recordEntry(String id,String name,String message,boolean success,String progress,long ms){
        try{
            JSONArray old=history(),list=new JSONArray();
            list.put(new JSONObject().put("id",id).put("name",name).put("at",System.currentTimeMillis())
                    .put("ms",ms).put("message",message).put("success",success).put("progress",progress));
            for(int i=0;i<Math.min(old.length(),49);i++)list.put(old.get(i));
            prefs.edit().putString("history",list.toString()).putString("last",message).apply();
        }catch(JSONException e){status(message);}
    }
    void clearHistory(){prefs.edit().remove("history").remove("last").remove("social.last").apply();}
}
