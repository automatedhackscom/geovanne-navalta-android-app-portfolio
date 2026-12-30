package com.geonavalta.appshare;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

final class TransferServer implements AutoCloseable {
    static final class Item {
        final File file;final String name,hash;final long size;
        Item(File f)throws IOException{
            file=f;name=f.getName();size=f.length();hash=FilesUtil.sha(f);
            if(!FilesUtil.artifact(name)||!name.equals(FilesUtil.safe(name)))throw new IOException("Invalid artifact");
        }
    }
    private final ServerSocket server;
    private final List<Item> items;
    private final String token;
    final long expiresAt;
    private final AtomicBoolean closed=new AtomicBoolean();
    final AtomicLong sentBytes=new AtomicLong(),completed=new AtomicLong();
    private final Set<Socket> clients=ConcurrentHashMap.newKeySet();
    private final ExecutorService workers=new ThreadPoolExecutor(4,4,0,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(4),new ThreadPoolExecutor.AbortPolicy());
    private final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();

    TransferServer(String ip,List<File> files,int minutes)throws IOException{
        if(!FilesUtil.localIpv4(ip)||files.isEmpty()||files.size()>100||minutes<1||minutes>60)
            throw new IOException("Invalid sharing settings");
        items=new ArrayList<>();
        for(File f:files)items.add(new Item(f));
        byte[] secret=new byte[16];new SecureRandom().nextBytes(secret);
        StringBuilder b=new StringBuilder();for(byte x:secret)b.append(String.format(Locale.US,"%02x",x&255));
        token=b.toString();
        server=new ServerSocket();
        try{server.bind(new InetSocketAddress(InetAddress.getByName(ip),0),8);}
        catch(IOException e){server.close();throw e;}
        expiresAt=System.currentTimeMillis()+minutes*60000L;
        timer.schedule(this::close,minutes,TimeUnit.MINUTES);
        Thread accept=new Thread(this::acceptLoop,"geo-lan-accept");accept.start();
    }
    String url(){return "http://"+server.getInetAddress().getHostAddress()+":"+server.getLocalPort()+"/"+token+"/";}
    boolean active(){return !closed.get()&&System.currentTimeMillis()<expiresAt;}
    int itemCount(){return items.size();}
    private void acceptLoop(){
        while(active()){
            try{
                Socket s=server.accept();clients.add(s);
                try{workers.execute(()->serve(s));}catch(RejectedExecutionException e){clients.remove(s);s.close();}
            }catch(IOException e){break;}
        }
        close();
    }
    private static String line(InputStream in,int max)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        for(int i=0;i<max;i++){
            int x=in.read();if(x<0){if(b.size()==0)return null;break;}
            if(x=='\n')return b.toString(StandardCharsets.US_ASCII.name());
            if(x!='\r')b.write(x);
        }
        throw new IOException("Invalid or oversized HTTP line");
    }
    private void serve(Socket s){
        try(Socket socket=s){
            socket.setSoTimeout(10000);
            InputStream in=new BufferedInputStream(socket.getInputStream());
            OutputStream out=new BufferedOutputStream(socket.getOutputStream());
            String first=line(in,2048);
            if(first==null)return;
            boolean endHeaders=false;
            for(int i=0;i<64;i++){
                String h=line(in,4096);if(h==null)return;if(h.isEmpty()){endHeaders=true;break;}
            }
            if(!endHeaders)return;
            String[] p=first.split(" ");
            if(p.length!=3||!p[0].equals("GET")){reply(out,405,"text/plain","GET only");return;}
            String prefix="/"+token+"/";
            if(!active()||!p[1].startsWith(prefix)){reply(out,404,"text/plain","Link not found or expired");return;}
            String path=p[1].substring(prefix.length());
            if(path.isEmpty()){
                StringBuilder html=new StringBuilder("<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width, initial-scale=1'><title>Geo AppShare</title><style>body{font:16px system-ui;background:#101823;color:#edf7ff;max-width:720px;margin:36px auto;padding:20px}li{background:#203041;margin:12px 0;padding:18px;border-radius:14px}a{color:#4ce2c1;overflow-wrap:anywhere}small{color:#bbcbdc}</style><h1>Geo AppShare</h1><p>Download the apps shared with you. Install only packages you trust.</p><ul>");
                for(int i=0;i<items.size();i++){
                    Item f=items.get(i);
                    html.append("<li><a href='download/").append(i).append("'>").append(f.name)
                        .append("</a><p>").append(FilesUtil.human(f.size)).append("</p><small>")
                        .append(f.name.endsWith(".zip")?"Split APK set — import into Geo AppShare":"Android APK")
                        .append("</small></li>");
                }
                html.append("</ul><p>This private link expires automatically.</p>");
                reply(out,200,"text/html; charset=utf-8",html.toString());return;
            }
            if(path.equals("catalog")){
                StringBuilder b=new StringBuilder();
                for(int i=0;i<items.size();i++){
                    Item f=items.get(i);b.append(i).append('\t').append(f.name).append('\t')
                        .append(f.size).append('\t').append(f.hash).append('\n');
                }
                reply(out,200,"text/plain; charset=utf-8",b.toString());return;
            }
            if(!path.matches("download/[0-9]{1,3}")){reply(out,404,"text/plain","Not found");return;}
            int index=Integer.parseInt(path.substring(9));
            if(index>=items.size()){reply(out,404,"text/plain","Not found");return;}
            Item item=items.get(index);
            if(item.file.length()!=item.size){reply(out,409,"text/plain","File changed");return;}
            header(out,200,"application/octet-stream",item.size,
                "Content-Disposition: attachment; filename=\""+item.name+"\"\r\nX-Content-SHA256: "+item.hash+"\r\n");
            try(InputStream file=new BufferedInputStream(new FileInputStream(item.file))){
                byte[] b=new byte[65536];int n;
                while((n=file.read(b))!=-1){
                    if(!active())throw new IOException("Session ended");
                    out.write(b,0,n);sentBytes.addAndGet(n);
                }
            }
            out.flush();completed.incrementAndGet();
        }catch(Exception ignored){}finally{clients.remove(s);}
    }
    private static void reply(OutputStream out,int status,String mime,String data)throws IOException{
        byte[] b=data.getBytes(StandardCharsets.UTF_8);
        header(out,status,mime,b.length,"Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'\r\n");
        out.write(b);out.flush();
    }
    private static void header(OutputStream out,int status,String type,long size,String extra)throws IOException{
        String reason=status==200?"OK":status==404?"Not Found":status==405?"Method Not Allowed":"Conflict";
        out.write(("HTTP/1.1 "+status+" "+reason+"\r\nContent-Type: "+type+
            "\r\nContent-Length: "+size+"\r\nConnection: close\r\nCache-Control: no-store\r\n"+
            "Referrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\n"+extra+"\r\n").getBytes(StandardCharsets.US_ASCII));
    }
    @Override public void close(){
        if(!closed.compareAndSet(false,true))return;
        try{server.close();}catch(IOException ignored){}
        for(Socket s:clients)try{s.close();}catch(IOException ignored){}
        workers.shutdownNow();timer.shutdownNow();
    }
}
