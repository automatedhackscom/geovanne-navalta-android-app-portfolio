package com.geo.countdown;

import android.content.*;
import org.json.*;
import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.*;

/** File picker exports: no storage permission, server, or automatic upload. */
final class SessionReport {
    static File resolve(Context c,String name){
        if(name==null||!name.matches("[0-9a-fA-F-]{36}_(screen|camera)\\.(jpg|png)"))return null;
        return new File(new File(c.getFilesDir(),"captures"),name);
    }
    static BigInteger activeSeconds(Context c,TaskStore.Task t,List<TaskStore.Event> events){
        BigInteger start=null,total=BigInteger.ZERO;
        for(TaskStore.Event e:events){
            switch(e.kind){
                case "START":case "RESUME":start=e.remaining;break;
                case "PAUSE":case "COMPLETED":case "STOP":case "RESET":
                    if(start!=null)total=total.add(SessionMath.used(start,e.remaining));start=null;break;
                default:break;
            }
        }
        if(start!=null&&"RUNNING".equals(t.status))total=total.add(SessionMath.used(start,State.remaining(c,t)));
        return total.divide(SecondsMath.THOUSAND);
    }
    private static String iso(long time){return time==0?"":new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX",Locale.US).format(new Date(time));}
    private static String esc(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;");}
    private static String csv(String... cells){StringJoiner j=new StringJoiner(",");for(String s:cells)j.add("\""+s.replace("\"","\"\"")+"\"");return j+"\r\n";}
    private static JSONObject eventJson(TaskStore.Event e)throws JSONException{
        return new JSONObject().put("eventId",e.id).put("sessionId",e.sessionId).put("event",e.kind).put("eventAt",iso(e.wall))
            .put("remainingSeconds",SecondsMath.seconds(e.remaining).toString()).put("screenStatus",e.screenStatus).put("cameraStatus",e.cameraStatus)
            .put("screenImage",e.screenPath).put("cameraImage",e.cameraPath).put("screenCapturedAt",iso(e.screenTime)).put("cameraCapturedAt",iso(e.cameraTime));
    }
    static void write(Context c,OutputStream out,String format)throws Exception{
        if("settings".equals(format)){out.write(backup(c).toString(2).getBytes(StandardCharsets.UTF_8));return;}
        TaskStore store=TaskStore.get(c);List<TaskStore.Task> tasks=store.history();
        JSONArray arr=new JSONArray();StringBuilder csv=new StringBuilder(csv("session_id","duration_seconds","session_status","remaining_seconds","created","finished","active_seconds","event","event_at","event_remaining_seconds","screen_status","screen_image","screen_captured_at","camera_status","camera_image","camera_captured_at"));
        StringBuilder html=new StringBuilder("<!doctype html><html lang='en'><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>Geo Countdown — Local sessions</title><style>body{font:16px system-ui;background:#101522;color:#e9eff8;max-width:1000px;margin:auto;padding:24px}article{background:#202a3c;border-radius:16px;padding:20px;margin-bottom:16px}h1,h2{color:#54e6c1}small{color:#b9c8dc}img{max-width:46%;vertical-align:top;margin:6px;border-radius:8px}p{overflow-wrap:anywhere}</style><h1>Geo Countdown — Session history</h1>");
        LinkedHashSet<String> images=new LinkedHashSet<>();
        for(TaskStore.Task t:tasks){
            List<TaskStore.Event> events=store.events(t.id);String rem=State.format(State.remaining(c,t)),active=activeSeconds(c,t,events).toString();
            JSONArray eventArray=new JSONArray();
            html.append("<article><h2>").append(esc(t.seconds.toString())).append(" seconds • ").append(esc(t.status)).append("</h2><p>Remaining: ").append(esc(rem)).append(" seconds | Tracked active: ").append(esc(active)).append(" seconds</p><small>").append(esc(iso(t.created))).append("</small>");
            if(events.isEmpty())csv.append(csv(t.id,t.seconds.toString(),t.status,rem,iso(t.created),iso(t.finished),active,"","","","","","","","",""));
            for(TaskStore.Event e:events){
                eventArray.put(eventJson(e));
                csv.append(csv(t.id,t.seconds.toString(),t.status,rem,iso(t.created),iso(t.finished),active,e.kind,iso(e.wall),State.format(e.remaining),e.screenStatus,e.screenPath,iso(e.screenTime),e.cameraStatus,e.cameraPath,iso(e.cameraTime)));
                html.append("<p><strong>").append(esc(e.kind)).append("</strong> • ").append(esc(iso(e.wall))).append(" • ").append(esc(State.format(e.remaining))).append(" seconds<br>Screen: ").append(esc(e.screenStatus)).append(" | Camera: ").append(esc(e.cameraStatus)).append("</p>");
                for(String p:new String[]{e.screenPath,e.cameraPath}){
                    File f=resolve(c,p);if(f!=null&&f.isFile()){images.add(p);if(format.equals("zip"))html.append("<img alt='Event capture' src='images/").append(esc(p)).append("'>");else html.append("<small>").append(esc(p)).append("</small> ");}
                }
            }
            html.append("</article>");
            arr.put(new JSONObject().put("sessionId",t.id).put("durationSeconds",t.seconds.toString()).put("status",t.status).put("remainingSeconds",rem).put("createdAt",iso(t.created)).put("finishedAt",iso(t.finished)).put("trackedActiveSeconds",active).put("events",eventArray));
        }
        html.append("</html>");String json=new JSONObject().put("version","2.1.0").put("sessions",arr).toString(2);
        switch(format){
            case "json":out.write(json.getBytes(StandardCharsets.UTF_8));break;
            case "csv":out.write(csv.toString().getBytes(StandardCharsets.UTF_8));break;
            case "html":out.write(html.toString().getBytes(StandardCharsets.UTF_8));break;
            case "zip":
                try(ZipOutputStream zip=new ZipOutputStream(out)){
                    entry(zip,"sessions.json",json);entry(zip,"sessions.csv",csv.toString());entry(zip,"index.html",html.toString());
                    byte[] buffer=new byte[32768];for(String name:images){
                        File f=resolve(c,name);if(f==null||!f.isFile())continue;
                        zip.putNextEntry(new ZipEntry("images/"+name));try(InputStream in=new FileInputStream(f)){int n;while((n=in.read(buffer))!=-1)zip.write(buffer,0,n);}zip.closeEntry();
                    }
                    zip.finish();
                }break;
            default:throw new IllegalArgumentException("Unknown export");
        }
    }
    private static void entry(ZipOutputStream zip,String path,String data)throws IOException{
        zip.putNextEntry(new ZipEntry(path));zip.write(data.getBytes(StandardCharsets.UTF_8));zip.closeEntry();
    }
    static int purge(Context c,int days){
        TaskStore store=TaskStore.get(c);int count=0;long cutoff=System.currentTimeMillis()-days*86400000L;
        for(TaskStore.Event e:store.events(null)){
            if(days!=0&&e.wall>=cutoff)continue;
            for(String type:new String[]{"screen","camera"}){
                String path=type.equals("screen")?e.screenPath:e.cameraPath;File f=resolve(c,path);
                if(f!=null&&(!f.exists()||f.delete())){count++;store.result(e.id,type,"DELETED",null,type.equals("screen")?e.screenTime:e.cameraTime);}
            }
        }return count;
    }
    private static final String[] BOOLS={"vibrate","overlay_compact","overlay_locked","overlay_snap","light_mode","camera_front","capture_extra","capture_png","capture_watermark"};
    private static final String[] INTS={"volume","repeat","overlay_size","overlay_opacity","ring_color","capture_resolution","capture_quality","retention_days"};
    private static final int[] DEFAULTS={100,30,176,95,0xff54e6c1,1920,90,0};
    static JSONObject backup(Context c)throws JSONException{
        SharedPreferences p=State.p(c);JSONObject obj=new JSONObject().put("version",1);
        for(String k:BOOLS)obj.put(k,p.getBoolean(k,k.equals("vibrate")||k.equals("overlay_snap")||k.equals("camera_front")));
        for(int i=0;i<INTS.length;i++)obj.put(INTS[i],p.getInt(INTS[i],DEFAULTS[i]));
        obj.put("draft_seconds",p.getString("draft_seconds","300"));return obj;
    }
    static void restore(Context c,InputStream input)throws Exception{
        if(input==null)throw new IOException("No input");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
        while((n=input.read(buffer))!=-1){if(bytes.size()+n>65536)throw new IOException("Backup too large");bytes.write(buffer,0,n);}
        JSONObject o=new JSONObject(bytes.toString("UTF-8"));if(o.getInt("version")!=1)throw new IOException("Version");
        SharedPreferences.Editor ed=State.p(c).edit();
        for(String k:BOOLS)if(o.has(k))ed.putBoolean(k,o.getBoolean(k));
        for(int i=0;i<INTS.length;i++){
            String k=INTS[i];if(!o.has(k))continue;int v=o.getInt(k);
            switch(k){
                case "volume":v=Math.max(0,Math.min(100,v));break;
                case "repeat":if(v!=5&&v!=15&&v!=30&&v!=60)v=30;break;
                case "overlay_size":v=Math.max(144,Math.min(240,v));break;
                case "overlay_opacity":v=Math.max(50,Math.min(100,v));break;
                case "capture_resolution":v=Math.max(640,Math.min(2560,v));break;
                case "capture_quality":v=Math.max(60,Math.min(100,v));break;
                case "retention_days":if(v!=0&&v!=7&&v!=30&&v!=90)v=0;break;
                case "ring_color":v|=0xff000000;break;
            }ed.putInt(k,v);
        }
        if(o.has("draft_seconds"))ed.putString("draft_seconds",SecondsMath.parseSeconds(o.getString("draft_seconds")).toString());
        ed.apply(); // No camera/screen/overlay enable or permission state is imported.
    }
}
