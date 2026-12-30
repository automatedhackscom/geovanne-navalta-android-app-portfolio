package com.geo.automation;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.WebView;
import org.json.*;
import java.util.Locale;

/** Main-thread state machine with cancel tokens, bounded waits, and single-step execution. */
final class Runner {
    interface Host {
        WebView web();
        boolean loading();
        boolean navigate(String url);
        boolean tabAction(String action,int index);
        boolean navigation(String action);
        void capture() throws Exception;
        void log(String message);
        void state(String state,int completed,int total,int iteration,int repeat);
        void finished(String state, int done, int total, long elapsed, JSONObject vars);
    }
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Host host;
    private JSONArray steps;
    private JSONObject vars = new JSONObject();
    private int index, token, repeat, iteration, completed, total;
    private boolean active, paused, single, busy;
    private long started, deadline, defaultTimeout, delay, pausedAt;
    private Runnable pending;
    Runner(Host host) { this.host=host; }
    boolean active(){return active;}
    boolean paused(){return paused;}
    JSONObject variables(){return vars;}
    void start(JSONArray source,int repetitions,long timeout,long stepDelay,boolean step) {
        if(active) stop();
        steps=source; repeat=Math.max(1,Math.min(100,repetitions));
        defaultTimeout=timeout;delay=stepDelay;single=step;
        index=completed=0;iteration=1;total=repeat*steps.length();vars=new JSONObject();
        active=true;paused=false;busy=false;pending=null;token++;started=SystemClock.elapsedRealtime();
        host.log("Started • "+steps.length()+" steps × "+repeat); publish("Running"); begin(token);
    }
    void stop(){if(active) finish("Stopped");}
    void error(String message){if(active) fail(message);}
    void pause(){
        if(!active||paused)return;
        single=false;paused=true;pausedAt=SystemClock.elapsedRealtime();publish("Paused");
    }
    void resume(boolean one){
        if(!active||!paused)return;
        if(deadline>0)deadline+=SystemClock.elapsedRealtime()-pausedAt;
        paused=false;single=one;publish("Running");
        if(pending!=null){Runnable r=pending;pending=null;r.run();}
    }
    private void publish(String state){host.state(state,completed,total,iteration,repeat);}
    private boolean valid(int t){return active&&t==token;}
    private void schedule(int t,Runnable task,long ms) {
        h.postDelayed(()->{if(!valid(t))return;if(paused){pending=task;return;}task.run();},Math.max(0,ms));
    }
    private void begin(int t){
        if(!valid(t))return;
        if(paused){pending=()->begin(t);return;}
        if(index>=steps.length()){
            if(iteration>=repeat){finish("Completed");return;}
            iteration++;index=0;vars=new JSONObject();
        }
        JSONObject o=steps.optJSONObject(index);
        deadline=SystemClock.elapsedRealtime()+o.optLong("timeoutMs",defaultTimeout);
        busy=true;host.log(String.format(Locale.US,"[%d/%d] %s",completed+1,total,Workflow.summary(o)));
        execute(t,o);
    }
    private void retry(int t,JSONObject o,String why){
        if(SystemClock.elapsedRealtime()>deadline){fail(why+" timeout");return;}
        schedule(t,()->execute(t,o),200);
    }
    private void execute(int t,JSONObject o){
        if(!valid(t))return;
        if(paused){pending=()->execute(t,o);return;}
        try{
            String a=o.getString("action");
            if(Workflow.NAV.contains(a)){
                boolean ok=a.equals("goto")?host.navigate(Workflow.resolve(o.getString("url"),vars)):host.navigation(a);
                if(!ok){fail("Navigation unavailable or URL is not HTTPS");return;}
                schedule(t,()->waitNavigation(t,o),250);return;
            }
            if(a.equals("newPage")||a.equals("switchPage")||a.equals("closePage")){
                if(!host.tabAction(a,o.optInt("index",-1))){fail("Tab operation unavailable");return;}
                complete(t,o,true);return;
            }
            if(a.equals("wait")){
                schedule(t,()->complete(t,o,true),o.optLong("ms",1000));return;
            }
            if(a.equals("setVariable")||a.equals("assertVariable")){
                String name=o.getString("name"),v=Workflow.value(o,vars);
                if(a.equals("setVariable"))vars.put(name,v);
                else if(!vars.has(name)||!v.equals(vars.getString(name))){fail("Variable assertion failed: "+name);return;}
                complete(t,o,true);return;
            }
            if(host.loading()){
                retry(t,o,"Page load");return;
            }
            if(a.equals("screenshot")){host.capture();complete(t,o,true);return;}
            if(host.web().getUrl()==null||!Workflow.secureUrl(host.web().getUrl())){
                fail("Open an HTTPS document first");return;
            }
            WebView current=host.web();String js=Workflow.javascript(o,vars);
            // Prevent a missing JS callback from leaving the run hung indefinitely.
            final boolean[] delivered={false};
            h.postDelayed(()->{if(valid(t)&&!delivered[0]){delivered[0]=true;fail("JavaScript callback timeout");}},Math.max(250,deadline-SystemClock.elapsedRealtime()));
            current.evaluateJavascript(js,result->{
                if(delivered[0]||!valid(t))return;delivered[0]=true;
                if(current!=host.web()){fail("Tab changed");return;}
                try{
                    JSONObject out=new JSONObject(result);
                    if(out.optBoolean("missing")){retry(t,o,"Selector");return;}
                    if(out.has("error")){fail(out.optString("error"));return;}
                    Object v=out.opt("value");
                    if(v instanceof JSONObject && ((JSONObject)v).optBoolean("retry")){retry(t,o,"Element");return;}
                    if(!out.optBoolean("ok")){fail("Invalid JavaScript response");return;}
                    complete(t,o,v==null?JSONObject.NULL:v);
                }catch(Exception e){fail("Invalid JavaScript result: "+e.getMessage());}
            });
        }catch(Exception e){fail(e.getMessage()==null?e.toString():e.getMessage());}
    }
    private void waitNavigation(int t,JSONObject o){
        if(!valid(t))return;
        if(!host.loading()){complete(t,o,host.web().getUrl());return;}
        if(SystemClock.elapsedRealtime()>deadline){fail("Navigation timeout");return;}
        schedule(t,()->waitNavigation(t,o),250);
    }
    private void complete(int t,JSONObject o,Object result){
        if(!valid(t))return;
        try{
            if(o.has("saveAs"))vars.put(o.getString("saveAs"),result==null?JSONObject.NULL:result);
            String action=o.getString("action");
            String msg = (action.equals("inputValue")||action.equals("setVariable"))?"[value captured]":String.valueOf(result);
            host.log("✓ "+action+"  "+(msg.length()>700?msg.substring(0,700)+"…":msg));
            completed++;index++;busy=false;
            if(completed==total){finish("Completed");return;}
            if(single&&!paused){single=false;paused=true;pausedAt=SystemClock.elapsedRealtime();}
            publish(paused?"Paused":"Running");
            schedule(t,()->begin(t),o.optLong("delayMs",delay));
        }catch(Exception e){fail(e.getMessage());}
    }
    private void fail(String message){host.log("✕ Step "+(completed+1)+": "+message);finish("Failed");}
    private void finish(String state){
        if(!active)return;
        active=false;paused=false;busy=false;token++;pending=null;h.removeCallbacksAndMessages(null);
        host.log(state+" • "+completed+"/"+total);publish(state);
        host.finished(state,completed,total,SystemClock.elapsedRealtime()-started,vars);
    }
    void destroy(){active=false;token++;h.removeCallbacksAndMessages(null);pending=null;}
}
