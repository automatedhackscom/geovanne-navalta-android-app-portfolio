package com.geonavalta.appshare;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.net.*;
import android.os.Build;
import java.io.*;
import java.net.*;
import java.util.*;
import javax.net.ssl.*;

final class DirectInstall {
    static final class Catalog {
        final DirectWire.Pair pair;final List<DirectWire.Item> items;
        Catalog(DirectWire.Pair pair,List<DirectWire.Item> items){this.pair=pair;this.items=items;}
    }
    private static SSLSocket connect(Context c,DirectWire.Pair pair)throws Exception{
        SSLContext tls=DirectServer.pinned(pair.fingerprint);
        Socket raw=null;SSLSocket ssl=null;
        try{
            ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
            if(cm!=null)for(Network n:cm.getAllNetworks()){
                NetworkCapabilities cap=cm.getNetworkCapabilities(n);
                if(cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
                    raw=n.getSocketFactory().createSocket();break;
                }
            }
            if(raw==null)raw=new Socket();
            raw.connect(new InetSocketAddress(pair.ip,pair.port),12000);
            raw.setSoTimeout(20000);
            ssl=(SSLSocket)tls.getSocketFactory().createSocket(raw,pair.ip,pair.port,true);
            DirectServer.secureProtocols(ssl);ssl.setSoTimeout(20000);ssl.startHandshake();return ssl;
        }catch(Exception e){
            if(ssl!=null)try{ssl.close();}catch(IOException ignored){}
            if(raw!=null)try{raw.close();}catch(IOException ignored){}
            throw e;
        }
    }
    private static void request(DataOutputStream out,DirectWire.Pair pair,int command)throws IOException{
        out.writeUTF(DirectWire.MAGIC);out.writeUTF(pair.token);out.writeByte(command);
    }
    static Catalog catalog(Context c,String code)throws Exception{
        DirectWire.Pair pair=DirectWire.Pair.parse(code);
        try(SSLSocket socket=connect(c,pair)){
            DataOutputStream out=new DataOutputStream(socket.getOutputStream());
            DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            request(out,pair,DirectWire.CATALOG);out.flush();
            int count=in.readInt();if(count<1||count>DirectWire.MAX_APPS)throw new IOException("Invalid app catalog");
            List<DirectWire.Item> items=new ArrayList<>();Set<String> packages=new HashSet<>();
            for(int i=0;i<count;i++){
                DirectWire.Item item=DirectWire.Item.read(in);
                if(!packages.add(item.pkg))throw new IOException("Duplicate package");
                items.add(item);
            }
            return new Catalog(pair,items);
        }
    }
    /** No receiver file export. Stream directly into OS-owned installation session. */
    static void install(Context c,Catalog catalog,int index,TransferClient.Progress progress)throws Exception{
        if(!c.getPackageManager().canRequestPackageInstalls())throw new IOException("Allow installation from Geo AppShare in Android settings first");
        DirectWire.Item selected=catalog.items.get(index);
        PackageInstaller installer=c.getPackageManager().getPackageInstaller();
        int sessionId=-1;boolean committed=false;
        try(SSLSocket socket=connect(c,catalog.pair)){
            DataOutputStream out=new DataOutputStream(socket.getOutputStream());
            DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            request(out,catalog.pair,DirectWire.STREAM);out.writeInt(index);out.flush();
            if(!DirectWire.MAGIC.equals(in.readUTF())||!selected.same(DirectWire.Item.read(in)))throw new IOException("Sender catalog changed — pair again");
            PackageInstaller.SessionParams p=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(selected.pkg);p.setSize(selected.total);
            if(Build.VERSION.SDK_INT>=31)p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
            sessionId=installer.createSession(p);
            try(PackageInstaller.Session session=installer.openSession(sessionId)){
                long completed=0;long[] last={0};
                for(int i=0;i<selected.parts.size();i++){
                    DirectWire.Part part=selected.parts.get(i);final long base=completed;
                    try(OutputStream stage=session.openWrite(i==0?"base.apk":"split_"+(i-1)+".apk",0,part.size)){
                        DirectWire.copyPart(in,stage,part,n->{
                            long now=System.currentTimeMillis();
                            if(now-last[0]>=200||base+n==selected.total){
                                progress.update(selected.label,base+n,selected.total);last[0]=now;
                            }
                        });
                        session.fsync(stage);
                    }
                    completed+=part.size;
                }
                if(in.readInt()!=DirectWire.DONE)throw new IOException("Missing transfer completion marker");
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
                Intent result=new Intent(c,InstallReceiver.class).setAction("com.geonavalta.appshare.INSTALL_RESULT");
                int flags=PendingIntent.FLAG_UPDATE_CURRENT;
                if(Build.VERSION.SDK_INT>=31)flags|=PendingIntent.FLAG_MUTABLE;
                session.commit(PendingIntent.getBroadcast(c,sessionId,result,flags).getIntentSender());
                committed=true;
            }
        }finally{
            if(!committed&&sessionId>=0)try{installer.abandonSession(sessionId);}catch(Exception ignored){}
        }
    }
}
