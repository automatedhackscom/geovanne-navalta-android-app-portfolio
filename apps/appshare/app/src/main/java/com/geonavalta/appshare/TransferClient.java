package com.geonavalta.appshare;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class TransferClient {
    interface Progress { void update(String label,long bytes,long total); }
    static final class Item {
        final int index;final String name,sha;final long size;
        Item(int i,String n,long s,String h){index=i;name=n;size=s;sha=h;}
        @Override public String toString(){return name+"  •  "+FilesUtil.human(size);}
    }
    static URL base(String raw)throws IOException {
        String input=raw.trim();
        if(!input.matches("http://[0-9.]+:[0-9]{1,5}/[0-9a-f]{32}/?"))
            throw new IOException("Paste the full Geo AppShare local URL");
        URL u=new URL(input.endsWith("/")?input:input+"/");
        if(!FilesUtil.localIpv4(u.getHost())||u.getPort()<1||u.getPort()>65535)
            throw new IOException("Only supported private IPv4 addresses are allowed");
        return u;
    }
    static HttpURLConnection connection(Context context,URL url)throws IOException{
        // Prefer the connected Wi-Fi network even when it has no internet validation.
        Network wifi=null;
        ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
        if(cm!=null)for(Network network:cm.getAllNetworks()){
            NetworkCapabilities cap=cm.getNetworkCapabilities(network);
            if(cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){wifi=network;break;}
        }
        HttpURLConnection c=(HttpURLConnection)(wifi==null?
                url.openConnection(Proxy.NO_PROXY):wifi.openConnection(url,Proxy.NO_PROXY));
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(20000);
        c.setRequestProperty("Accept-Encoding","identity");
        if(c.getResponseCode()!=200){int code=c.getResponseCode();c.disconnect();throw new IOException("Server HTTP "+code);}
        return c;
    }
    static List<Item> catalog(Context context,URL base)throws IOException{
        HttpURLConnection c=connection(context,new URL(base,"catalog"));
        try{
            ByteArrayOutputStream b=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){FilesUtil.copy(in,b,128*1024);}
            List<Item> items=new ArrayList<>();Set<String> seen=new HashSet<>();Set<Integer> indexes=new HashSet<>();
            for(String line:b.toString(StandardCharsets.UTF_8.name()).split("\\n")){
                if(line.isEmpty())continue;
                String[] p=line.split("\\t",-1);
                if(p.length!=4||!p[0].matches("[0-9]{1,3}")||!p[1].equals(FilesUtil.safe(p[1]))||
                    !FilesUtil.artifact(p[1])||!p[2].matches("[0-9]{1,12}")||!p[3].matches("[0-9a-f]{64}"))
                    throw new IOException("Invalid server catalog");
                long size=Long.parseLong(p[2]);int i=Integer.parseInt(p[0]);
                if(size<=0||size>FilesUtil.MAX_BYTES||i>=100||!seen.add(p[1])||!indexes.add(i))
                    throw new IOException("Invalid or repeated item");
                items.add(new Item(i,p[1],size,p[3]));
                if(items.size()>100)throw new IOException("Too many items");
            }
            if(items.isEmpty())throw new IOException("No shared apps");
            return items;
        }finally{c.disconnect();}
    }
    static List<File> receive(Context ctx,URL base,List<Item> items,Progress progress)throws IOException{
        File job=AppArchive.job(ctx);List<File> done=new ArrayList<>();
        long batch=0;
        try{
            for(Item i:items){
                if(i.size>FilesUtil.MAX_BYTES-batch)throw new IOException("Total download exceeds 4 GiB");
                batch+=i.size;
            }
            if(job.getUsableSpace()<batch+16*1024*1024)throw new IOException("Not enough free space");
            for(Item item:items){
                File part=new File(job,item.name+".part"), dest=new File(job,item.name);
                HttpURLConnection c=connection(ctx,new URL(base,"download/"+item.index));
                try {
                    long len=c.getHeaderFieldLong("Content-Length",-1);
                    if(len!=item.size||!item.sha.equals(c.getHeaderField("X-Content-SHA256")))
                        throw new IOException("Server metadata changed");
                    try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(part)){
                        byte[] b=new byte[65536];int n;long total=0,last=0;
                        while((n=in.read(b))!=-1){
                            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
                            total+=n;if(total>item.size)throw new IOException("Oversized response");
                            out.write(b,0,n);
                            if(System.currentTimeMillis()-last>200){progress.update(item.name,total,item.size);last=System.currentTimeMillis();}
                        }
                        if(total!=item.size)throw new IOException("Incomplete download");
                    }
                    if(!item.sha.equals(FilesUtil.sha(part)))throw new IOException("SHA-256 mismatch");
                    if(!part.renameTo(dest))throw new IOException("Cannot save download");
                    if(dest.getName().endsWith(".gshare.zip"))AppArchive.validateSplit(dest);
                    else if(ctx.getPackageManager().getPackageArchiveInfo(dest.getAbsolutePath(),0)==null)
                        throw new IOException("Not a valid Android APK");
                    done.add(dest);progress.update(item.name,item.size,item.size);
                }finally{c.disconnect();}
            }
            return done;
        }catch(Exception e){FilesUtil.delete(job);throw new IOException("Receive failed: "+e.getMessage(),e);}
    }
}
