package com.geo.automation;
import org.json.*;
import android.webkit.WebView;
import android.os.Handler;
import java.util.*;
import java.nio.file.*;
public class TestEngine {
 static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
 static JSONObject action(String a)throws Exception{return new JSONObject().put("action",a);}
 static class Host implements Runner.Host {
  WebView w=new WebView();String result="";int completed;int captures;boolean loading=false;boolean navigationOK=true;
  public WebView web(){return w;}public boolean loading(){return loading;}public boolean navigate(String u){return navigationOK;}
  public boolean tabAction(String a,int n){return true;}public boolean navigation(String a){return navigationOK;}
  public void capture(){captures++;}public void log(String s){}
  public void state(String s,int c,int t,int i,int r){completed=c;}
  public void finished(String s,int d,int t,long elapsed,JSONObject vars){result=s;}
 }
 public static void main(String[] args)throws Exception {
  check(Workflow.secureUrl("https://example.com"),"HTTPS accepted");
  check(!Workflow.secureUrl("http://example.com"),"HTTP rejected");
  check(!Workflow.secureUrl("https://name:pass@example.com"),"userinfo rejected");
  check(!Workflow.secureUrl("javascript:alert(1)"),"JS URL rejected");
  JSONObject vars=new JSONObject().put("word","hello");
  check(Workflow.resolve("X ${word}",vars).equals("X hello"),"Variable substitution");
  try{Workflow.resolve("${missing}",vars);throw new AssertionError("missing variable accepted");}catch(JSONException expected){}
  int jsCount=0;StringBuilder output=new StringBuilder();
  Set<String> nativeActions=new HashSet<>(Arrays.asList("goto","reload","back","forward","newPage","switchPage","closePage","wait","screenshot","setVariable","assertVariable"));
  for(String a:Workflow.ACTIONS){
   JSONObject o=action(a).put("selector","#sample").put("value","hello").put("name","word").put("url","https://example.com").put("index",0).put("code","document.title");
   Workflow.validate(o);
   if(!nativeActions.contains(a)){String js=Workflow.javascript(o,vars);output.append(JSONObject.quote(js)).append("\n");jsCount++;}
  }
  Files.writeString(Path.of(args[0]),output);
  check(Workflow.ACTIONS.length==new HashSet<>(Arrays.asList(Workflow.ACTIONS)).size(),"Unique actions");
  Host h=new Host();Runner r=new Runner(h);
  JSONArray flow=new JSONArray().put(action("wait").put("ms",10)).put(action("title").put("saveAs","test")).put(action("screenshot"));
  r.start(flow,2,500,10,false);Handler.drain();check(h.result.equals("Completed")&&h.completed==6&&h.captures==2,"Repeated run");
  h=new Host();r=new Runner(h);r.start(flow,1,500,10,true);Handler.drain();check(r.paused()&&h.completed==1,"Single step pauses");
  r.resume(true);Handler.drain();check(r.paused()&&h.completed==2,"Step resumes exactly one action");
  r.resume(false);Handler.drain();check(h.result.equals("Completed"),"Resume completes");
  h=new Host();r=new Runner(h);r.start(flow,1,500,10,false);r.stop();Handler.drain();check(h.result.equals("Stopped")&&h.completed==0,"Stop cancels pending wait");
  h=new Host();h.w.response="{\"missing\":true}";r=new Runner(h);r.start(new JSONArray().put(action("click").put("selector","#nope")),1,500,0,false);Handler.drain();check(h.result.equals("Failed"),"Missing selector times out");
  h=new Host();h.w.response="{\"error\":\"test error\"}";r=new Runner(h);r.start(new JSONArray().put(action("title")),1,500,0,false);Handler.drain();check(h.result.equals("Failed"),"JS errors fail run");
  System.out.println("PASS: "+Workflow.ACTIONS.length+" unique actions; "+jsCount+" JS generators; URL and variable checks; repeat, step, resume, stop, selector timeout and JS errors in simulated runner");
 }
}
