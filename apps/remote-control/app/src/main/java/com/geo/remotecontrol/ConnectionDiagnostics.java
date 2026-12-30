package com.geo.remotecontrol;

import java.net.*;
import java.security.cert.*;
import javax.net.ssl.*;
import java.util.Locale;

/** Purposefully never exposes raw exception messages, pairing codes, or certificates. */
final class ConnectionDiagnostics {
    record Result(String code,String explanation){}
    static Result classify(Throwable error,String stage){
        // Inner certificate failures take precedence over generic outer TLS alerts.
        Throwable t=error;boolean ssl=false;
        for(int i=0;t!=null&&i<12;i++,t=t.getCause()){
            if(t instanceof CertificateNotYetValidException||t instanceof CertificateExpiredException)
                return new Result("CERT_DATE","Certificate date is invalid. Correct automatic date/time on both phones and start a new QR session.");
            String m=t.getMessage()==null?"":t.getMessage().toLowerCase(Locale.ROOT);
            if(m.contains("fingerprint mismatch")||m.contains("invalid pin"))
                return new Result("CERT_PIN","Certificate did not match this QR. Stop and scan a fresh QR from the intended host.");
        }
        t=error;
        for(int i=0;t!=null&&i<12;i++,t=t.getCause()){
            ssl|=t instanceof SSLException;
            String m=t.getMessage()==null?"":t.getMessage().toLowerCase(Locale.ROOT);
            if(m.contains("all secure tls profiles failed"))
                return new Result("TLS_RECOVERY_FAILED","All secure profiles failed. Open TLS diagnostics for the per-profile result; retry with a fresh local approval.");
            if(t instanceof java.security.KeyStoreException||m.contains("keystore")||m.contains("private key"))
                return new Result("KEYSTORE","The crypto provider could not use the session identity. A fresh identity will be tried during host setup; keep device security enabled.");
            if(m.contains("no suitable certificate")||m.contains("no available authentication scheme")||m.contains("no suitable signature algorithm")||m.contains("signature algorithm")||m.contains("unsupported signature"))
                return new Result("TLS_AUTH","TLS provider could not select a compatible signing identity.");
            if(m.contains("certificate_unknown")||m.contains("bad_certificate")||m.contains("certificate unknown"))
                return new Result("TLS_CERT","TLS provider rejected the certificate; check the per-profile results and device clocks.");
            if(t instanceof BindException)
                return new Result("BIND","Host cannot bind the selected private IP. Reconnect Wi-Fi/VPN and select the actual host address.");
            if(t instanceof NoRouteToHostException||t instanceof UnknownHostException)
                return new Result("ROUTE","Host network is unreachable. Check Wi-Fi/private VPN and use a fresh QR.");
            if(t instanceof ConnectException)
                return new Result("CONNECT","Connection refused or unavailable. Check that the host QR is still active and on the reachable network.");
            if(t instanceof SocketTimeoutException)
                return new Result("TIMEOUT","Connection or handshake timed out. Keep both phones online and generate a fresh QR.");
            if(m.contains("handshake_failure")||m.contains("handshake failure"))ssl=true;
            if(m.contains("cipher suite")||m.contains("no shared cipher")||m.contains("protocol version")||m.contains("no cipher"))
                return new Result("TLS_COMPAT","TLS provider has no matching secure cipher or protocol. Update Android and use the same Geo version on both devices.");
        }
        if(ssl)
            return new Result("TLS_HANDSHAKE","Secure handshake failed. Check the host diagnostic, update both apps, verify clocks, and scan a newly generated QR.");
        return new Result(stage,"Connection could not finish this step. Review the host status and try a fresh approved session.");
    }
    static String describe(Throwable error,String stage){
        Result r=classify(error,stage);
        // Class name only; never raw data from a peer or exception message.
        StringBuilder types=new StringBuilder();
        Throwable cause=error;
        for(int i=0;i<6&&cause!=null;i++,cause=cause.getCause()){
            if(i>0)types.append(" > ");
            types.append(cause.getClass().getSimpleName());
        }
        return "["+r.code()+"] "+r.explanation()+" ("+types+")";
    }
}
