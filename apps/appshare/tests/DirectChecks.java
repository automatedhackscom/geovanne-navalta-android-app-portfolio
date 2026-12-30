package com.geonavalta.appshare;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import javax.net.ssl.*;

public final class DirectChecks {
    static int passed=0;
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);passed++;System.out.println("PASS "+name);}
    interface Action{void run()throws Exception;}
    static void rejects(Action a,String name)throws Exception{
        try{a.run();}catch(IOException expected){check(true,name);return;}
        throw new AssertionError(name);
    }
    static SSLSocket connect(DirectWire.Pair p,String pin)throws Exception{
        SSLContext context=DirectServer.pinned(pin);
        SSLSocket s=(SSLSocket)context.getSocketFactory().createSocket();
        try{s.connect(new InetSocketAddress(p.ip,p.port),4000);s.setSoTimeout(4000);DirectServer.secureProtocols(s);s.startHandshake();return s;}
        catch(Exception e){s.close();throw e;}
    }
    static void request(SSLSocket s,String token,int command,int index)throws Exception{
        DataOutputStream out=new DataOutputStream(s.getOutputStream());
        out.writeUTF(DirectWire.MAGIC);out.writeUTF(token);out.writeByte(command);
        if(command==DirectWire.STREAM)out.writeInt(index);out.flush();
    }
    public static void main(String[] args)throws Exception{
        String token="12".repeat(16),fingerprint="ab".repeat(32);
        DirectWire.Pair p=new DirectWire.Pair("192.168.1.2",12345,token,fingerprint);
        check(DirectWire.Pair.parse(p.code()).code().equals(p.code()),"pairing code round trip");
        rejects(()->DirectWire.Pair.parse(p.code().replace("192.168.1.2","8.8.8.8")),"public endpoint rejected");
        rejects(()->DirectWire.Pair.parse(p.code().replace("12345","65536")),"invalid port rejected");
        rejects(()->DirectWire.Pair.parse(p.code()+"x"),"tampered pair code rejected");
        byte[] base="example base bytes".getBytes(),split="example split bytes".getBytes();
        DirectWire.Part pa=new DirectWire.Part(base.length,DirectWire.hex(DirectWire.digest().digest(base)));
        DirectWire.Part pb=new DirectWire.Part(split.length,DirectWire.hex(DirectWire.digest().digest(split)));
        DirectWire.Item item=new DirectWire.Item("com.example.test","Test app","1.0",List.of(pa,pb));
        ByteArrayOutputStream wire=new ByteArrayOutputStream();item.write(new DataOutputStream(wire));
        check(item.same(DirectWire.Item.read(new DataInputStream(new ByteArrayInputStream(wire.toByteArray())))),"split catalog round trip");
        rejects(()->new DirectWire.Part(0,pa.sha),"zero length rejected");
        rejects(()->new DirectWire.Part(FilesUtil.MAX_BYTES+1,pa.sha),"oversized part rejected");
        rejects(()->new DirectWire.Item("com.example","A","1",List.of(new DirectWire.Part(FilesUtil.MAX_BYTES,pa.sha),pb)),"oversized app rejected");
        byte[] framed=Arrays.copyOf(base,base.length+1);framed[base.length]=99;
        ByteArrayInputStream input=new ByteArrayInputStream(framed);ByteArrayOutputStream output=new ByteArrayOutputStream();
        DirectWire.copyPart(input,output,pa,n->{});
        check(Arrays.equals(base,output.toByteArray())&&input.read()==99,"stream honors exact part framing");
        rejects(()->DirectWire.copyPart(new ByteArrayInputStream(Arrays.copyOf(base,base.length-1)),new ByteArrayOutputStream(),pa,n->{}),"truncated part rejected");
        byte[] changed=base.clone();changed[0]^=1;
        rejects(()->DirectWire.copyPart(new ByteArrayInputStream(changed),new ByteArrayOutputStream(),pa,n->{}),"checksum mismatch rejected");

        if(args.length<2){System.out.println("SKIP encrypted socket integration (no test key store supplied)");return;}
        KeyStore ks=KeyStore.getInstance("PKCS12");
        try(InputStream file=new FileInputStream(args[0])){ks.load(file,args[1].toCharArray());}
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(ks,args[1].toCharArray());
        SSLContext tls=SSLContext.getInstance("TLS");tls.init(km.getKeyManagers(),null,new SecureRandom());
        String actual=DirectWire.hex(DirectWire.digest().digest(((X509Certificate)ks.getCertificate("test")).getEncoded()));
        try(SSLServerSocket listener=(SSLServerSocket)tls.getServerSocketFactory().createServerSocket(0,2,InetAddress.getLoopbackAddress())){
            listener.setSoTimeout(6000);
            DirectServer.secureProtocols(listener);
            Thread listenerThread=new Thread(()->{
                for(int i=0;i<2;i++)try(SSLSocket socket=(SSLSocket)listener.accept()){
                    socket.setSoTimeout(4000);socket.startHandshake();socket.getOutputStream().write(42);
                }catch(IOException ignored){}
            });
            listenerThread.start();
            DirectWire.Pair local=new DirectWire.Pair(InetAddress.getLoopbackAddress().getHostAddress(),listener.getLocalPort(),token,actual);
            rejects(()->{try(SSLSocket s=connect(local,"ff".repeat(32))){}}, "TLS wrong fingerprint rejected");
            try(SSLSocket s=connect(local,actual)){check(s.getInputStream().read()==42,"TLS matching fingerprint accepted");}
            listenerThread.join(7000);
        }
        String ip=null;
        for(NetworkInterface net:Collections.list(NetworkInterface.getNetworkInterfaces())){
            for(InetAddress address:Collections.list(net.getInetAddresses()))if(FilesUtil.localIpv4(address.getHostAddress())){ip=address.getHostAddress();break;}
            if(ip!=null)break;
        }
        if(ip==null){System.out.println("SKIP encrypted LAN integration (no private local interface)");System.out.println("Total passed: "+passed);return;}
        File dir=Files.createTempDirectory("geo-direct-test").toFile();
        try{
            File f=new File(dir,"base"),g=new File(dir,"split");
            Files.write(f.toPath(),base);Files.write(g.toPath(),split);
            try(DirectServer server=new DirectServer(ip,List.of(new DirectServer.Source(item,List.of(f,g))),1,tls,actual,()->{})){
                DirectWire.Pair pair=DirectWire.Pair.parse(server.code());
                rejects(()->{try(SSLSocket s=connect(pair,"ff".repeat(32))){}}, "mismatched certificate pin rejected");
                try(SSLSocket s=connect(pair,pair.fingerprint)){
                    request(s,"ff".repeat(16),DirectWire.CATALOG,0);
                    check(s.getInputStream().read()==-1,"incorrect pairing token denied");
                }
                try(SSLSocket s=connect(pair,pair.fingerprint)){
                    request(s,pair.token,DirectWire.CATALOG,0);
                    DataInputStream in=new DataInputStream(s.getInputStream());
                    check(in.readInt()==1&&item.same(DirectWire.Item.read(in)),"encrypted catalog with matching pin");
                }
                try(SSLSocket s=connect(pair,pair.fingerprint)){
                    request(s,pair.token,DirectWire.STREAM,0);
                    DataInputStream in=new DataInputStream(s.getInputStream());
                    check(in.readUTF().equals(DirectWire.MAGIC)&&item.same(DirectWire.Item.read(in)),"stream metadata matches catalog");
                    ByteArrayOutputStream a=new ByteArrayOutputStream(),b=new ByteArrayOutputStream();
                    DirectWire.copyPart(in,a,pa,n->{});DirectWire.copyPart(in,b,pb,n->{});
                    check(Arrays.equals(a.toByteArray(),base)&&Arrays.equals(b.toByteArray(),split)&&in.readInt()==DirectWire.DONE,"encrypted base + split bytes match");
                }
                server.close();check(!server.active(),"stop closes session");
            }
        }finally{FilesUtil.delete(dir);}
        System.out.println("Total passed: "+passed);
    }
}
