package com.geo.hotspotmanager;
import android.content.Context;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class ReceiverClient {
    final Context context; final Data data;
    ReceiverClient(Context c){context=c;data=Data.get(c);}
    JSONObject request(String path,JSONObject payload,boolean authenticated)throws Exception{
        return new JSONObject(new String(raw(path,payload,authenticated,1024*1024),StandardCharsets.UTF_8));
    }
    byte[] raw(String path,JSONObject payload,boolean authenticated,int max)throws Exception{
        String host=data.prefs.getString("receiver_host","");
        if(!NetworkTools.validPrivate(host))throw new IOException("Enter a private hotspot IPv4 address");
        if(authenticated){Data.put(payload,"id",data.prefs.getString("receiver_id",""));Data.put(payload,"token",data.prefs.getString("receiver_token",""));}
        URL url=new URL("http://"+host+":"+LocalServer.PORT+path);
        HttpURLConnection c=NetworkTools.connection(context,url);
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(3500);c.setReadTimeout(5000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
            byte[] b=payload.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(b.length);try(OutputStream out=c.getOutputStream()){out.write(b);}
            if(c.getResponseCode()!=200){InputStream e=c.getErrorStream();String detail=e==null?"HTTP "+c.getResponseCode():new String(LocalServer.readLimited(e,4096),StandardCharsets.UTF_8);throw new IOException(detail);}
            try(InputStream in=c.getInputStream()){return LocalServer.readLimited(in,max);}
        }finally{c.disconnect();}
    }
    void join(String host,String code,String name)throws Exception{
        if(!NetworkTools.validPrivate(host))throw new IOException("Invalid private IPv4");
        data.prefs.edit().putString("receiver_host",host).apply();
        JSONObject j=request("/join",Data.obj("pair",code,"name",name,"kind","android"),false);
        data.prefs.edit().putString("receiver_id",j.getString("id")).putString("receiver_token",j.getString("token")).apply();
    }
    JSONArray poll()throws Exception{return request("/poll",new JSONObject(),true).getJSONArray("messages");}
    void receipt(String id,String status)throws Exception{request("/receipt",Data.obj("message",id,"status",status),true);}
    void reply(String message)throws Exception{request("/reply",Data.obj("body",message),true);}
    byte[] file(String id)throws Exception{return raw("/file",Data.obj("message",id),true,10*1024*1024);}
}
