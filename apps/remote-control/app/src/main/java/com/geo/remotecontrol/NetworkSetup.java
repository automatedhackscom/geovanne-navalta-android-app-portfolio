package com.geo.remotecontrol;

import android.content.Context;
import android.net.*;
import java.net.Inet4Address;
import java.util.*;

/** Recommend an actual locally assigned IPv4 on the active VPN/Wi-Fi route. */
final class NetworkSetup {
    static String preferred(Context context,List<String> available){
        try{
            ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
            if(cm==null)return null;
            Network active=cm.getActiveNetwork();
            if(active==null)return null;
            NetworkCapabilities capabilities=cm.getNetworkCapabilities(active);
            if(capabilities==null)return null;
            if(!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    &&!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    &&!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))return null;
            LinkProperties link=cm.getLinkProperties(active);
            if(link==null)return null;
            List<String> matches=new ArrayList<>();
            for(LinkAddress a:link.getLinkAddresses())if(a.getAddress() instanceof Inet4Address){
                String ip=a.getAddress().getHostAddress();
                if(available.contains(ip)&&Protocol.allowedIp(ip)&&!matches.contains(ip))matches.add(ip);
            }
            return matches.size()==1?matches.get(0):null;
        }catch(RuntimeException unavailable){return null;}
    }
}
