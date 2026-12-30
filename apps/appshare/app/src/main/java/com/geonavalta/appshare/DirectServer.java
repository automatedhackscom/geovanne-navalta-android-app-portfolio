package com.geonavalta.appshare;

import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.security.cert.CertificateException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.ssl.*;

/** Source files are read in place. Never creates an APK export or split ZIP. */
final class DirectServer implements AutoCloseable {
    static final class Source {
        final DirectWire.Item item;final List<File> files;
        Source(DirectWire.Item item,List<File> files){this.item=item;this.files=new ArrayList<>(files);}
    }
    private final SSLServerSocket server;
    private final List<Source> sources;
    private final DirectWire.Pair pair;
    private final AtomicBoolean closed=new AtomicBoolean();
    private final Set<Socket> clients=ConcurrentHashMap.newKeySet();
    private final ExecutorService workers=new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(2),new ThreadPoolExecutor.AbortPolicy());
    private final ScheduledExecutorService expiry=Executors.newSingleThreadScheduledExecutor();
    private final Runnable cleanup;
    final long expiresAt;
    final AtomicLong sentBytes=new AtomicLong(),completed=new AtomicLong();
    DirectServer(String ip,List<Source> sources,int minutes,SSLContext tls,String fingerprint,Runnable cleanup)throws IOException{
        if(!FilesUtil.localIpv4(ip)||sources.isEmpty()||sources.size()>DirectWire.MAX_APPS||minutes<1||minutes>60)
            throw new IOException("Invalid direct session settings");
        this.sources=new ArrayList<>(sources);this.cleanup=cleanup;
        byte[] token=new byte[16];new SecureRandom().nextBytes(token);
        server=(SSLServerSocket)tls.getServerSocketFactory().createServerSocket();
        try{
            secureProtocols(server);
            server.bind(new InetSocketAddress(InetAddress.getByName(ip),0),4);
        }catch(Exception e){server.close();throw new IOException("Could not listen on Wi-Fi",e);}
        pair=new DirectWire.Pair(ip,server.getLocalPort(),DirectWire.hex(token),fingerprint);
        expiresAt=System.currentTimeMillis()+minutes*60000L;
        expiry.schedule(this::close,minutes,TimeUnit.MINUTES);
        new Thread(this::accept,"geo-direct-accept").start();
    }
    static SSLContext pinned(String fingerprint)throws Exception{
        X509TrustManager trust=new X509TrustManager(){
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException("Client certificates not supported");}
            public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{
                try{
                    if(c==null||c.length!=1)throw new CertificateException("Unexpected certificate chain");
                    c[0].checkValidity();
                    String actual=DirectWire.hex(DirectWire.digest().digest(c[0].getEncoded()));
                    if(!DirectWire.equal(actual,fingerprint))throw new CertificateException("Pairing certificate mismatch");
                }catch(java.io.IOException e){throw new CertificateException(e);}
            }
        };
        SSLContext tls=SSLContext.getInstance("TLS");tls.init(null,new TrustManager[]{trust},new SecureRandom());return tls;
    }
    private static String[] protocols(String[] supported){
        List<String> p=new ArrayList<>();
        for(String s:supported)if(s.equals("TLSv1.2")||s.equals("TLSv1.3"))p.add(s);
        return p.toArray(new String[0]);
    }
    static void secureProtocols(SSLServerSocket s){s.setEnabledProtocols(protocols(s.getSupportedProtocols()));}
    static void secureProtocols(SSLSocket s){s.setEnabledProtocols(protocols(s.getSupportedProtocols()));}
    boolean active(){return !closed.get()&&System.currentTimeMillis()<expiresAt;}
    String code(){return pair.code();}
    int itemCount(){return sources.size();}
    private void accept(){
        try{
            while(active()){
                SSLSocket s=(SSLSocket)server.accept();clients.add(s);
                if(!active()){clients.remove(s);s.close();break;}
                try{workers.submit(()->serve(s));}
                catch(RejectedExecutionException e){clients.remove(s);s.close();}
            }
        }catch(IOException ignored){}finally{close();}
    }
    private void serve(SSLSocket s){
        try(SSLSocket socket=s){
            socket.setSoTimeout(20000);socket.startHandshake();
            DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            if(!active()||!DirectWire.MAGIC.equals(in.readUTF())||!DirectWire.equal(pair.token,in.readUTF()))return;
            int command=in.readUnsignedByte();
            if(command==DirectWire.CATALOG){
                out.writeInt(sources.size());for(Source source:sources)source.item.write(out);out.flush();return;
            }
            if(command!=DirectWire.STREAM)return;
            int index=in.readInt();if(index<0||index>=sources.size())return;
            Source source=sources.get(index);out.writeUTF(DirectWire.MAGIC);source.item.write(out);out.flush();
            for(int i=0;i<source.files.size();i++){
                File f=source.files.get(i);DirectWire.Part part=source.item.parts.get(i);
                if(f.length()!=part.size)throw new IOException("Installed package changed");
                try(InputStream file=new BufferedInputStream(new FileInputStream(f))){
                    final long[] last={0};
                    DirectWire.copyPart(file,out,part,n->{
                        if(!active())throw new IOException("Session ended");
                        sentBytes.addAndGet(n-last[0]);last[0]=n;
                    });
                    if(file.read()!=-1)throw new IOException("Installed package changed");
                }
            }
            out.writeInt(DirectWire.DONE);out.flush();completed.incrementAndGet();
        }catch(IOException|RuntimeException ignored){}finally{clients.remove(s);}
    }
    @Override public void close(){
        if(!closed.compareAndSet(false,true))return;
        try{server.close();}catch(IOException ignored){}
        for(Socket s:clients)try{s.close();}catch(IOException ignored){}
        workers.shutdownNow();expiry.shutdownNow();cleanup.run();
    }
}
