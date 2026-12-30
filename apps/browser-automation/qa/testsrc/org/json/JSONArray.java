package org.json;
import java.util.*;
public class JSONArray {
 private final List<Object> items=new ArrayList<>();
 public JSONArray(){}
 public JSONArray(String s)throws JSONException {if(!s.equals("[]"))throw new JSONException("Fixture parser only");}
 public int length(){return items.size();}
 public JSONArray put(Object x){items.add(x);return this;}
 public JSONObject getJSONObject(int n)throws JSONException{try{return (JSONObject)items.get(n);}catch(Exception e){throw new JSONException("invalid index");}}
 public JSONObject optJSONObject(int n){try{return getJSONObject(n);}catch(Exception e){return null;}}
}
