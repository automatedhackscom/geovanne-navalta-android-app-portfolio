package org.json;
import java.util.*;
public class JSONObject {
 public static final Object NULL=new Object(){public String toString(){return "null";}};
 private final Map<String,Object> map=new LinkedHashMap<>();
 public JSONObject(){}
 public JSONObject(String s)throws JSONException {
  if(s.equals("{\"ok\":true,\"value\":true}")){put("ok",true);put("value",true);}
  else if(s.equals("{\"missing\":true}"))put("missing",true);
  else if(s.equals("{\"error\":\"test error\"}"))put("error","test error");
  else if(!s.equals("{}"))throw new JSONException("Fixture parser only");
 }
 public JSONObject put(String k,Object v)throws JSONException{map.put(k,v);return this;}
 public boolean has(String k){return map.containsKey(k);}
 public String getString(String k)throws JSONException{if(!has(k))throw new JSONException("Missing "+k);return String.valueOf(map.get(k));}
 public long getLong(String k)throws JSONException{try{return Long.parseLong(getString(k));}catch(Exception e){throw new JSONException(k);}}
 public int getInt(String k)throws JSONException{return (int)getLong(k);}
 public String optString(String k){return optString(k,"");}
 public String optString(String k,String fallback){return has(k)?String.valueOf(map.get(k)):fallback;}
 public long optLong(String k,long fallback){try{return getLong(k);}catch(Exception e){return fallback;}}
 public int optInt(String k,int fallback){return (int)optLong(k,fallback);}
 public Object opt(String k){return map.get(k);}
 public boolean optBoolean(String k){return Boolean.TRUE.equals(map.get(k));}
 public static String quote(String s){return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n")+"\"";}
}
