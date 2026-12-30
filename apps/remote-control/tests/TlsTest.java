package com.geo.remotecontrol;
import java.io.*;
import java.security.*;
import java.security.cert.*;
import javax.net.ssl.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

public final class TlsTest {
    private static void check(boolean value,String msg){if(!value)throw new AssertionError(msg);}
    public static void main(String[] args)throws Exception{
        for(String algorithm:new String[]{"EC","RSA"}){
            SessionIdentity.Identity identity=SessionIdentity.create(algorithm);
            X509Certificate cert=identity.certificate();
            check(cert.getVersion()==3,"X.509 version");
            check(cert.getBasicConstraints()==-1,"Not a CA");
            check(cert.getKeyUsage()[0],"Digital signature usage");
            cert.verify(cert.getPublicKey());cert.checkValidity();
            check(!identity.fingerprint().equals(SessionIdentity.create(algorithm).fingerprint()),"Fresh identity");
            String modern=PinnedTransport.selfTest(identity.context(),identity.fingerprint(),false);
            String legacy=PinnedTransport.selfTest(identity.context(),identity.fingerprint(),true);
            check("TLSv1.3".equals(modern)||"TLSv1.2".equals(modern),"Secure negotiation");
            check("TLSv1.2".equals(legacy),"Forced TLS 1.2");
            System.out.println("PASS actual "+algorithm+" generated certificate and pinned JVM "+modern+" + "+legacy+" handshakes");
            try{
                PinnedTransport.selfTest(identity.context(),"0".repeat(64),false);
                throw new AssertionError("Incorrect pin accepted");
            }catch(SSLException rejected){
                check("CERT_PIN".equals(ConnectionDiagnostics.classify(rejected,"TLS").code()),"Mismatch not classified");
            }
        }
        System.out.println("PASS incorrect PIN rejected for EC and RSA; fresh identities have different pins");
        // Wrong validity even when the certificate's pin matches.
        KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);KeyPair pair=g.generateKeyPair();
        long now=System.currentTimeMillis();
        for(long[] dates:new long[][]{{now-172800000L,now-86400000L},{now+86400000L,now+172800000L}}){
            X509Certificate cert=SessionIdentity.certificate(pair,dates[0],dates[1]);
            KeyStore ks=KeyStore.getInstance("PKCS12");ks.load(null,null);
            char[] pw="testpass".toCharArray();ks.setKeyEntry("test",pair.getPrivate(),pw,new java.security.cert.Certificate[]{cert});
            KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(ks,pw);
            SSLContext host=SSLContext.getInstance("TLS");host.init(km.getKeyManagers(),null,new SecureRandom());
            try{PinnedTransport.selfTest(host,Protocol.fingerprint(cert.getEncoded()),true);throw new AssertionError("Invalid certificate date accepted");}
            catch(SSLException rejected){check("CERT_DATE".equals(ConnectionDiagnostics.classify(rejected,"TLS").code()),"Certificate date classification: "+rejected+" cause "+rejected.getCause());}
        }
        System.out.println("PASS expired and not-yet-valid certificates rejected despite matching PIN");
        List<String> trace=new ArrayList<>();AtomicInteger count=new AtomicInteger();
        Tls.HostIdentity recovered=Tls.recover(()->false,step->{},trace::add,profile->{
            if(count.incrementAndGet()<3)throw new SSLHandshakeException("no shared cipher");
            check(profile.algorithm().equals("RSA")&&profile.tls12Only(),"Recovery order");
            SessionIdentity.Identity id=SessionIdentity.create(profile.algorithm());
            return new Tls.HostIdentity(id.context(),id.fingerprint(),profile,PinnedTransport.selfTest(id.context(),id.fingerprint(),profile.tls12Only()));
        });
        check(recovered.profile().tls12Only()&&trace.size()==3&&trace.get(2).startsWith("PASS"),"Recovery trace");
        try{Tls.recover(()->true,step->{},trace::add,p->{throw new AssertionError("Cancelled attempted");});throw new AssertionError("Cancellation ignored");}
        catch(CancellationException expected){}
        count.set(0);
        try{Tls.recover(()->false,step->{},trace::add,p->{count.incrementAndGet();throw new SSLHandshakeException("no shared cipher");});
            throw new AssertionError("All profiles failed but returned identity");
        }catch(SSLException expected){check(count.get()==4&&"TLS_RECOVERY_FAILED".equals(ConnectionDiagnostics.classify(expected,"HOST").code()),"Recovery bounded");}
        System.out.println("PASS bounded automatic recovery, actual alternate handshake, cancellation and fail-closed final outcome");
        try{PinnedTransport.pinned("invalid");throw new AssertionError("Invalid PIN accepted");}catch(CertificateException rejected){}
        check(!PinnedTransport.approvedCipher("TLS_RSA_WITH_AES_128_GCM_SHA256"),"No static RSA");
        check(!PinnedTransport.approvedCipher("TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA"),"No CBC");
        check("TLS_COMPAT".equals(ConnectionDiagnostics.classify(new SSLHandshakeException("no shared cipher"),"TLS").code()),"Compatibility classification");
        check("CONNECT".equals(ConnectionDiagnostics.classify(new ConnectException(),"TCP").code()),"TCP classification");
        check("TIMEOUT".equals(ConnectionDiagnostics.classify(new SocketTimeoutException(),"TCP").code()),"Timeout classification");
        check("BIND".equals(ConnectionDiagnostics.classify(new BindException(),"HOST").code()),"Bind classification");
        String privateValue="GRC7|192.168.1.2|12345|secret";
        check(!ConnectionDiagnostics.describe(new IOException(privateValue),"PAIRING").contains(privateValue),"diagnostic leaked secret");
        System.out.println("PASS secure cipher allowlist, redacted diagnostics and invalid PIN format");
    }
}
