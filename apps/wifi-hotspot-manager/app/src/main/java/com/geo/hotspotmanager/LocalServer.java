package com.geo.hotspotmanager;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

final class LocalServer implements Closeable {
    static final int PORT=8787, MAX_BODY=65536;
    final Data data; final Context context;
    final ServerSocket listener;
    final ThreadPoolExecutor workers=new ThreadPoolExecutor(3,12,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(48));
    final Map<String,Long> joinTimes=new HashMap<>();
    volatile boolean running=true;
    private final byte[] page;
    final String ip;
    LocalServer(Context c,String ip) throws IOException {
        if(!NetworkTools.validPrivate(ip))throw new IOException("Select a private IPv4 address.");
        this.context=c;data=Data.get(c);this.ip=ip;
        try(InputStream in=c.getAssets().open("portal.html")){page=readLimited(in,256*1024);}
        listener=new ServerSocket();listener.setReuseAddress(true);listener.bind(new InetSocketAddress(ip,PORT),32);
        new Thread(this::accept,"geo-http").start();
    }
    static byte[] readLimited(InputStream in,int limit) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("Size exceeds limit");out.write(b,0,n);}return out.toByteArray();
    }
    private void accept(){
        while(running){try{Socket s=listener.accept();try{workers.execute(()->handle(s));}catch(RejectedExecutionException e){s.close();}}catch(IOException e){if(running)data.event("Local server accept failed");}}
    }
    private static String line(InputStream in,int max) throws IOException {
        ByteArrayOutputStream b=new ByteArrayOutputStream();int ch;
        while((ch=in.read())!=-1){if(ch=='\n')break;if(ch!='\r')b.write(ch);if(b.size()>max)throw new IOException("Header too long");}
        return ch==-1&&b.size()==0?null:b.toString(StandardCharsets.US_ASCII.name());
    }
    private void handle(Socket socket){
        try(Socket s=socket){
            s.setSoTimeout(5000);
            InputStream in=new BufferedInputStream(s.getInputStream());OutputStream out=s.getOutputStream();
            String first=line(in,1024);if(first==null)return;String[] q=first.split(" ");if(q.length!=3)return;
            String method=q[0], path=q[1], remote=s.getInetAddress().getHostAddress();
            if(!s.getInetAddress().isSiteLocalAddress())return;
            Map<String,String> headers=new HashMap<>();
            for(int i=0;i<50;i++){String h=line(in,2048);if(h==null)return;if(h.isEmpty())break;if(i==49)throw new IOException("Too many headers");int pos=h.indexOf(':');if(pos>0)headers.put(h.substring(0,pos).toLowerCase(Locale.ROOT),h.substring(pos+1).trim());}
            String origin=headers.get("origin");if(origin!=null&&!origin.equals("http://"+ip+":"+PORT)){json(out,403,Data.obj("error","Origin prohibited"));return;}
            if("GET".equals(method)&&"/".equals(path)){response(out,200,"text/html; charset=utf-8",page);return;}
            if(!"POST".equals(method)){json(out,405,Data.obj("error","POST required"));return;}
            int size;try{size=Integer.parseInt(headers.getOrDefault("content-length","-1"));}catch(Exception e){size=-1;}
            if(size<0||size>MAX_BODY||headers.containsKey("transfer-encoding")){json(out,413,Data.obj("error","Invalid request size"));return;}
            byte[] bytes=new byte[size];new DataInputStream(in).readFully(bytes);
            JSONObject body=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            try {
                if(path.equals("/join")){
                    synchronized(joinTimes){long now=System.currentTimeMillis();if(joinTimes.size()>512)joinTimes.clear();if(now-joinTimes.getOrDefault(remote,0L)<2000)throw new IOException("Wait before pairing again");joinTimes.put(remote,now);}
                    JSONObject response=data.join(body.optString("pair"),body.optString("name","Receiver"),remote,"browser".equals(body.optString("kind"))?"browser":"android");json(out,200,response);return;
                }
                String id=body.optString("id");
                data.auth(id,body.optString("token"),remote);
                switch(path){
                    case "/poll": json(out,200,Data.obj("messages",data.poll(id)));break;
                    case "/receipt":
                        data.receipt(id,body.optString("message"),"read".equals(body.optString("status"))?"read":"delivered");json(out,200,Data.obj("ok",true));break;
                    case "/reply":
                        String msg=Data.limit(body.optString("body").trim(),8000);
                        if(msg.isEmpty())throw new IOException("Reply is empty");
                        data.add("replies",Data.obj("id",UUID.randomUUID().toString(),"client",id,"body",msg,"time",System.currentTimeMillis()),1000);json(out,200,Data.obj("ok",true));break;
                    case "/file":
                        JSONObject f=data.reserveFile(id,body.optString("message"));
                        File file=new File(f.optString("path"));
                        if(!file.isFile()||!file.getCanonicalPath().startsWith(new File(context.getFilesDir(),"shared").getCanonicalPath()+File.separator)||file.length()!=f.optLong("size"))throw new IOException("File unavailable");
                        headers(out,200,"application/octet-stream",file.length());
                        try(InputStream fi=new FileInputStream(file)){byte[] bb=new byte[8192];int n;long sent=0,started=System.nanoTime(),rate=f.optLong("rate")*1024L;while((n=fi.read(bb))!=-1){out.write(bb,0,n);sent+=n;if(rate>0){long wait=(sent*1000L/rate)-(System.nanoTime()-started)/1000000L;if(wait>0)try{Thread.sleep(wait);}catch(InterruptedException e){Thread.currentThread().interrupt();break;}}}}out.flush();break;
                    default: json(out,404,Data.obj("error","Not found"));
                }
            }catch(IOException e){json(out,403,Data.obj("error",Data.limit(e.getMessage(),200)));}
        }catch(Exception ignored){}
    }
    private static void json(OutputStream out,int code,JSONObject obj)throws IOException{response(out,code,"application/json; charset=utf-8",obj.toString().getBytes(StandardCharsets.UTF_8));}
    private static void response(OutputStream o,int code,String type,byte[] b)throws IOException{headers(o,code,type,b.length);o.write(b);o.flush();}
    private static void headers(OutputStream o,int code,String type,long size)throws IOException{
        String h="HTTP/1.1 "+code+(code==200?" OK":" Error")+"\r\nContent-Type: "+type+"\r\nContent-Length: "+size+"\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src 'self' blob:; base-uri 'none'; form-action 'none'; frame-ancestors 'none'\r\n\r\n";
        o.write(h.getBytes(StandardCharsets.US_ASCII));
    }
    public void close(){running=false;try{listener.close();}catch(IOException ignored){}workers.shutdownNow();}
}
