package com.geo.remotecontrol;

import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Pure Java pinned transport, shared by Android and local cryptographic regression tests. */
final class PinnedTransport {
    static SSLContext pinned(String pin)throws Exception{
        if(pin==null||!pin.matches("[a-f0-9]{64}"))throw new CertificateException("Invalid pin");
        X509TrustManager trust=new X509TrustManager(){
            public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException("Unexpected client certificate");}
            public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{
                try{
                    if(c==null||c.length!=1||!Protocol.same(pin,Protocol.fingerprint(c[0].getEncoded())))
                        throw new CertificateException("Host fingerprint mismatch");
                    c[0].checkValidity();
                }catch(CertificateException e){throw e;}catch(Exception e){throw new CertificateException(e);}
            }
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
        };
        SSLContext context=SSLContext.getInstance("TLS");context.init(null,new TrustManager[]{trust},new SecureRandom());return context;
    }
    private static boolean tls13Cipher(String cipher){
        return cipher.equals("TLS_AES_128_GCM_SHA256")||cipher.equals("TLS_AES_256_GCM_SHA384")
                ||cipher.equals("TLS_CHACHA20_POLY1305_SHA256");
    }
    static boolean approvedCipher(String cipher){
        return tls13Cipher(cipher)||((cipher.startsWith("TLS_ECDHE_ECDSA_")||cipher.startsWith("TLS_ECDHE_RSA_"))
                &&(cipher.contains("_GCM_")||cipher.contains("CHACHA20_POLY1305")));
    }
    static void modern(SSLSocket socket,boolean tls12Only){
        java.util.List<String> supported=java.util.Arrays.asList(socket.getSupportedProtocols());
        java.util.List<String> protocols=new java.util.ArrayList<>();
        if(!tls12Only&&supported.contains("TLSv1.3"))protocols.add("TLSv1.3");
        if(supported.contains("TLSv1.2"))protocols.add("TLSv1.2");
        if(protocols.isEmpty())throw new IllegalStateException("No supported secure protocol version");
        socket.setEnabledProtocols(protocols.toArray(new String[0]));
        java.util.List<String> suites=new java.util.ArrayList<>();
        for(String cipher:socket.getSupportedCipherSuites()){
            if(approvedCipher(cipher)&&(!tls13Cipher(cipher)||protocols.contains("TLSv1.3")))
                suites.add(cipher);
        }
        if(suites.isEmpty())throw new IllegalStateException("No supported authenticated cipher suite");
        socket.setEnabledCipherSuites(suites.toArray(new String[0]));
    }
    static String validateNegotiated(SSLSocket socket)throws SSLException{
        SSLSession session=socket.getSession();
        String protocol=session.getProtocol();
        if((!protocol.equals("TLSv1.2")&&!protocol.equals("TLSv1.3"))||!approvedCipher(session.getCipherSuite()))
            throw new SSLException("Unsafe negotiated TLS profile");
        return protocol;
    }
    /** Loopback only: verify PKI and provider behavior before publishing any QR. */
    static String selfTest(SSLContext hostContext,String fingerprint,boolean tls12Only)throws Exception{
        InetAddress loop=InetAddress.getByName("127.0.0.1");
        try(SSLServerSocket listener=(SSLServerSocket)hostContext.getServerSocketFactory().createServerSocket()){
            listener.bind(new InetSocketAddress(loop,0));listener.setSoTimeout(5000);
            FutureTask<Void> hostTask=new FutureTask<>(()->{
                try(SSLSocket peer=(SSLSocket)listener.accept()){
                    peer.setUseClientMode(false);peer.setSoTimeout(5000);modern(peer,tls12Only);peer.startHandshake();validateNegotiated(peer);
                    if(peer.getInputStream().read()!=42)throw new IOException("Local TLS test read failed");
                    peer.getOutputStream().write(73);peer.getOutputStream().flush();
                }
                return null;
            });
            Thread worker=new Thread(hostTask,"geo-tls-selftest");worker.setDaemon(true);worker.start();
            try(Socket raw=new Socket()){
                String negotiated;
                raw.connect(new InetSocketAddress(loop,listener.getLocalPort()),3000);raw.setSoTimeout(5000);
                try(SSLSocket client=(SSLSocket)pinned(fingerprint).getSocketFactory().createSocket(raw,"127.0.0.1",listener.getLocalPort(),true)){
                    client.setUseClientMode(true);client.setSoTimeout(5000);modern(client,false);client.startHandshake();negotiated=validateNegotiated(client);
                    client.getOutputStream().write(42);client.getOutputStream().flush();
                    if(client.getInputStream().read()!=73)throw new IOException("Local TLS test response failed");
                }
                hostTask.get(6,TimeUnit.SECONDS);
                return negotiated;
            }finally{hostTask.cancel(true);}
        }
    }
}
