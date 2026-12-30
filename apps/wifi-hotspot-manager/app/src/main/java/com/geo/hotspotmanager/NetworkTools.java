package com.geo.hotspotmanager;

import android.content.*;
import android.net.*;
import android.net.wifi.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

final class NetworkTools {
    static List<String> privateIps(){
        List<String> ips=new ArrayList<>();
        try{
            Enumeration<NetworkInterface> ifs=NetworkInterface.getNetworkInterfaces();
            while(ifs.hasMoreElements()){
                NetworkInterface n=ifs.nextElement();
                if(!n.isUp()||n.isLoopback())continue;
                for(InetAddress a:Collections.list(n.getInetAddresses()))
                    if(a instanceof Inet4Address&&a.isSiteLocalAddress()&&!a.isLoopbackAddress())ips.add(a.getHostAddress()+"  ("+n.getName()+")");
            }
        }catch(Exception ignored){}return ips;
    }
    static boolean validPrivate(String ip){
        if(ip==null||!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))return false;
        try{InetAddress a=InetAddress.getByName(ip);return a instanceof Inet4Address&&a.isSiteLocalAddress()&&!a.isLoopbackAddress();}catch(Exception e){return false;}
    }
    static String ipOnly(String s){return s.split(" ")[0];}
    static HttpURLConnection connection(Context c, URL url) throws IOException {
        ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
        for(Network n:cm.getAllNetworks()){
            NetworkCapabilities caps=cm.getNetworkCapabilities(n);
            if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return (HttpURLConnection)n.openConnection(url);
        }
        return (HttpURLConnection)url.openConnection();
    }
    static String wifiQr(String ssid,String password,String type){
        return "WIFI:T:"+type+";S:"+esc(ssid)+";P:"+esc(password)+";;";
    }
    static String esc(String s){return s.replace("\\","\\\\").replace(";","\\;").replace(",","\\,").replace(":","\\:").replace("\"","\\\"");}
    static String password(){String alphabet="ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#%";java.security.SecureRandom r=new java.security.SecureRandom();StringBuilder b=new StringBuilder();for(int i=0;i<18;i++)b.append(alphabet.charAt(r.nextInt(alphabet.length())));return b.toString();}
    static String diagnostics(Context c,String host) {
        StringBuilder b=new StringBuilder();
        try {
            long start=System.nanoTime(); InetAddress[] a=InetAddress.getAllByName(host);
            b.append("DNS: ").append(a[0].getHostAddress()).append(" in ").append((System.nanoTime()-start)/1000000).append(" ms\n");
            int success=0;long sum=0;
            for(int i=0;i<3;i++){long t=System.nanoTime();try(Socket s=new Socket()){s.connect(new InetSocketAddress(a[0],443),1800);success++;sum+=(System.nanoTime()-t)/1000000;}catch(Exception ignored){}}
            b.append("TCP/443 success: ").append(success).append("/3; failed: ").append(3-success).append("/3\n");
            if(success>0)b.append("Mean TCP connect latency: ").append(sum/success).append(" ms\n");
            b.append("TCP failures are not ICMP packet loss.\n");
        }catch(Exception e){b.append("DNS/connect error: ").append(e.getMessage()).append("\n");}
        b.append("Local IPv4 interfaces: ").append(privateIps());
        return b.toString();
    }
    static String channels(Context c){
        try{WifiManager w=c.getApplicationContext().getSystemService(WifiManager.class);List<ScanResult> scan=w.getScanResults();Map<Integer,Integer> counts=new TreeMap<>();for(ScanResult r:scan){int f=r.frequency;int channel=f==2484?14:f<2500?(f-2407)/5:f<5925?(f-5000)/5:(f-5950)/5; if(f>=2400)counts.merge(channel,1,Integer::sum);}return scan.isEmpty()?"No cached scan results. Android may require Location permission and enabled Location; this app does not request precise location on Android 13+.":counts.toString()+"\nCounts of visible APs by channel (cached; not utilization).";}catch(Exception e){return "Channel scan restricted: "+e.getMessage();}
    }
}
