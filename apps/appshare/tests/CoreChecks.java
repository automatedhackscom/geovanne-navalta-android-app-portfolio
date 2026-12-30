package com.geonavalta.appshare;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class CoreChecks {
    private static void check(boolean pass,String message){
        if(!pass)throw new AssertionError(message);System.out.println("PASS "+message);
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("geo-share-test").toFile();
        try{
            check(FilesUtil.localIpv4("192.168.43.1"),"hotspot IPv4");
            check(FilesUtil.localIpv4("10.0.0.1"),"private IPv4");
            check(FilesUtil.localIpv4("172.16.42.2"),"private subnet");
            check(!FilesUtil.localIpv4("172.32.1.2"),"public IP rejected");
            check(!FilesUtil.localIpv4("127.0.0.1"),"loopback rejected");
            check(!FilesUtil.localIpv4("192.168.1.999"),"invalid octet rejected");
            check(!FilesUtil.localIpv4("192.168.01.2"),"ambiguous octet rejected");
            check(!FilesUtil.safe("../../hello.apk").contains("/"),"path separators removed");
            File a=new File(dir,"com.example_1.apk");
            Files.writeString(a.toPath(),"abc");
            check(FilesUtil.sha(a).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),"SHA-256 standard vector");
            boolean limited=false;
            try{FilesUtil.copy(new ByteArrayInputStream(new byte[12]),new ByteArrayOutputStream(),11);}catch(IOException e){limited=true;}
            check(limited,"copy size limit enforced");
            File zip=new File(dir,"com.example_1.gshare.zip");
            FilesUtil.zip(zip,List.of(a),List.of("base.apk"));
            try(ZipFile z=new ZipFile(zip)){check(z.getEntry("base.apk")!=null,"ZIP APK entry preserved");}
            try{new TransferServer("127.0.0.1",List.of(a),1);throw new AssertionError("loopback accepted");}
            catch(IOException expected){System.out.println("PASS server rejects non-local-network bind address");}
            String ip=args.length==0?null:args[0];
            if(ip==null){
                try{for(NetworkInterface iface:Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    for(InetAddress addr:Collections.list(iface.getInetAddresses())) {
                        if(FilesUtil.localIpv4(addr.getHostAddress())){ip=addr.getHostAddress();break;}
                    }
                    if(ip!=null)break;
                }}catch(Exception ignored){}
            }
            if(ip==null){System.out.println("SKIP socket integration: no private IPv4 interface");return;}
            try(TransferServer server=new TransferServer(ip,List.of(a),1)){
                URL base=new URL(server.url());
                HttpURLConnection catalog=(HttpURLConnection)new URL(base,"catalog").openConnection(Proxy.NO_PROXY);
                catalog.setConnectTimeout(3000);catalog.setReadTimeout(3000);
                try(InputStream in=catalog.getInputStream()){
                    String text=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
                    check(text.contains(FilesUtil.sha(a)),"catalog contains exact SHA-256");
                }finally{catalog.disconnect();}
                HttpURLConnection download=(HttpURLConnection)new URL(base,"download/0").openConnection(Proxy.NO_PROXY);
                download.setConnectTimeout(3000);download.setReadTimeout(3000);
                try(InputStream in=download.getInputStream()){check(Arrays.equals(in.readAllBytes(),Files.readAllBytes(a.toPath())),"HTTP APK matches original");}
                finally{download.disconnect();}
                HttpURLConnection invalid=(HttpURLConnection)new URL("http://"+ip+":"+base.getPort()+"/wrong/catalog").openConnection(Proxy.NO_PROXY);
                invalid.setConnectTimeout(3000);invalid.setReadTimeout(3000);
                check(invalid.getResponseCode()==404,"incorrect token denied");invalid.disconnect();
            }
        }finally{FilesUtil.delete(dir);}
    }
}
