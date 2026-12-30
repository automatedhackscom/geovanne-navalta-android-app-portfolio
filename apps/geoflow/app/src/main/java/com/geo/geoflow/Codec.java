package com.geo.geoflow;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import static com.geo.geoflow.Routine.*;

/** Shared by v1 preferences, picker drafts and user-selected JSON documents. */
final class Codec {
    static final int MAX_BYTES=2*1024*1024, MAX_IMPORT=200;
    private static final String FORMAT="com.geo.geoflow.routines";

    static JSONObject step(Step s) throws JSONException {
        JSONObject out=new JSONObject().put("kind",s.kind.name()).put("pkg",s.pkg).put("class",s.activity)
                .put("label",s.label).put("x",s.x).put("y",s.y).put("x2",s.endX).put("y2",s.endY)
                .put("duration",s.duration).put("delay",s.delay);
        if(s.gesture())out.put("repeats",s.repeats).put("interval",s.interval);
        if(s.kind==Kind.TEXT)out.put("text",s.text);
        return out;
    }
    private static String string(JSONObject o,String key) throws JSONException {
        Object v=o.get(key);
        if(!(v instanceof String))throw new JSONException(key);
        return (String)v;
    }
    private static int integer(JSONObject o,String key) throws JSONException {
        Object v=o.get(key);
        if(!(v instanceof Integer) && !(v instanceof Long))throw new JSONException(key);
        long n=((Number)v).longValue();
        if(n<Integer.MIN_VALUE || n>Integer.MAX_VALUE)throw new JSONException(key);
        return (int)n;
    }
    static Step readStep(JSONObject o) throws JSONException {
        Step s=new Step(Kind.valueOf(string(o,"kind")));
        s.pkg=string(o,"pkg");s.activity=string(o,"class");s.label=string(o,"label");
        s.x=integer(o,"x");s.y=integer(o,"y");s.endX=integer(o,"x2");s.endY=integer(o,"y2");
        s.duration=integer(o,"duration");s.delay=integer(o,"delay");
        if(o.has("repeats"))s.repeats=integer(o,"repeats");
        if(o.has("interval"))s.interval=integer(o,"interval");
        if(s.kind==Kind.TEXT)s.text=string(o,"text");
        return s;
    }
    static JSONObject encode(Routine r) throws JSONException {
        JSONArray steps=new JSONArray();
        for(Step s:r.steps)steps.put(step(s));
        return new JSONObject().put("name",r.name).put("id",r.id).put("rounds",r.rounds)
                .put("countdown",r.startSeconds).put("gap",r.roundGap).put("pinned",r.pinned).put("steps",steps);
    }
    static Routine decode(JSONObject item,boolean external) throws JSONException {
        Routine r=new Routine(string(item,"name"));
        if(!external)r.id=string(item,"id");
        r.rounds=integer(item,"rounds");r.startSeconds=integer(item,"countdown");
        if(item.has("gap"))r.roundGap=integer(item,"gap");
        r.pinned=item.optBoolean("pinned",false);
        JSONArray a=item.getJSONArray("steps");
        if(a.length()>MAX_STEPS)throw new JSONException("steps");
        for(int j=0;j<a.length();j++){
            Step s=readStep(a.getJSONObject(j));
            if(external && s.kind==Kind.OPEN){
                if(s.pkg.length()>255 || s.activity.length()>512 || !clean(s.activity)
                        || s.label.length()>256 || !clean(s.label))throw new JSONException("target");
                if(PRACTICE.equals(s.pkg)){s.activity="";s.label="Practice";}
                else if(!s.pkg.matches("[a-zA-Z][a-zA-Z0-9_.]*") || "com.geo.geoflow".equals(s.pkg))
                    throw new JSONException("package");
            }
            if(external && s.kind!=Kind.OPEN)s.pkg=s.label=s.activity="";
            r.steps.add(s);
        }
        if(r.steps.isEmpty()){
            if(r.rounds<1 || r.rounds>MAX_ROUNDS || r.startSeconds<1 || r.startSeconds>30
                    || r.roundGap<0 || r.roundGap>60000)throw new JSONException("draft");
        }else if(r.error()!=null)throw new JSONException("routine");
        if(external && (r.name.trim().isEmpty() || !clean(r.name) || r.name.length()>256))
            throw new JSONException("name");
        if(external)r.name=shortName(r.name.trim(),"");
        return r;
    }
    static String pack(List<Routine> routines) throws JSONException {
        if(routines.isEmpty() || routines.size()>MAX_IMPORT)throw new JSONException("count");
        JSONArray all=new JSONArray();
        for(Routine r:routines){
            JSONObject encoded=encode(r);
            decode(encoded,true);
            all.put(encoded);
        }
        String data=new JSONObject().put("format",FORMAT).put("version",1).put("routines",all).toString();
        if(data.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new JSONException("size");
        return data;
    }
    static String read(InputStream input) throws IOException {
        if(input==null)throw new IOException();
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];
        int size;
        while((size=input.read(buffer))!=-1){
            if(data.size()+size>MAX_BYTES)throw new IOException("2 MiB");
            data.write(buffer,0,size);
        }
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data.toByteArray())).toString();
    }
    // Limit nesting before org.json performs its recursive parse. Reject comments, single quotes
    // and trailing documents so a lenient Android JSONTokener cannot skip structural delimiters.
    static void structure(String data) throws JSONException {
        int depth=0;boolean quoted=false,escaped=false,closed=false;
        for(int i=0;i<data.length();i++){
            char c=data.charAt(i);
            if(quoted){
                if(escaped)escaped=false;
                else if(c==92)escaped=true;
                else if(c=='"')quoted=false;
                continue;
            }
            if(Character.isWhitespace(c))continue;
            if(closed || depth==0 && c!='{' || c==39 || c=='/' || c=='#')throw new JSONException("JSON");
            if(c=='"')quoted=true;
            else if(c=='{' || c=='['){if(++depth>8)throw new JSONException("depth");}
            else if(c=='}' || c==']'){if(--depth==0)closed=true;}
        }
        if(!closed || quoted)throw new JSONException("JSON");
    }
    static ArrayList<Routine> unpack(String data) throws JSONException {
        if(data.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new JSONException("size");
        structure(data);
        JSONObject file=new JSONObject(data);
        if(!FORMAT.equals(string(file,"format")) || integer(file,"version")!=1)throw new JSONException("format");
        JSONArray list=file.getJSONArray("routines");
        if(list.length()<1 || list.length()>MAX_IMPORT)throw new JSONException("count");
        ArrayList<Routine> result=new ArrayList<>();
        for(int i=0;i<list.length();i++)result.add(decode(list.getJSONObject(i),true));
        return result;
    }
}
