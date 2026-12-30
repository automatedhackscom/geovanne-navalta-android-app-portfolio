package com.geo.remotecontrol;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import java.security.spec.ECGenParameterSpec;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;

/** Fresh, RAM-only identity. Uses JCA signing and standard X.509 parsing.
 * The small DER writer encodes a fixed certificate template, never peer input.
 * No AndroidKeyStore hardware signing dependency or private-key file. */
final class SessionIdentity {
    record Identity(SSLContext context, X509Certificate certificate, String fingerprint) {}
    private static final SecureRandom RNG = new SecureRandom();
    static Identity create(String algorithm) throws Exception {
        if(!"EC".equals(algorithm)&&!"RSA".equals(algorithm))
            throw new GeneralSecurityException("Unsupported identity algorithm");
        KeyPairGenerator generator=KeyPairGenerator.getInstance(algorithm);
        if("EC".equals(algorithm))generator.initialize(new ECGenParameterSpec("secp256r1"),RNG);
        else generator.initialize(2048,RNG);
        KeyPair pair=generator.generateKeyPair();
        long now=System.currentTimeMillis();
        X509Certificate cert=certificate(pair,now-24*60*60_000L,now+7*24*60*60_000L);
        cert.checkValidity();
        cert.verify(pair.getPublic());
        // Standard in-memory keystore and KeyManagerFactory (no alias-selection guessing).
        char[] password=Protocol.randomToken().toCharArray();
        try{
            KeyStore store=KeyStore.getInstance("PKCS12");
            store.load(null,password);
            store.setKeyEntry("session",pair.getPrivate(),password,new java.security.cert.Certificate[]{cert});
            KeyManagerFactory factory=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(store,password);
            SSLContext context=SSLContext.getInstance("TLS");
            context.init(factory.getKeyManagers(),null,RNG);
            return new Identity(context,cert,Protocol.fingerprint(cert.getEncoded()));
        }finally{Arrays.fill(password,'\0');}
    }
    static X509Certificate certificate(KeyPair pair,long from,long until)throws Exception{
        boolean ec="EC".equals(pair.getPublic().getAlgorithm());
        if(!ec&&!"RSA".equals(pair.getPublic().getAlgorithm()))throw new GeneralSecurityException("Unsupported identity");
        // sha256WithRSAEncryption + required NULL, or ecdsa-with-SHA256 without parameters.
        byte[] signatureAlgorithm=ec?seq(der(6,new byte[]{0x2a,(byte)0x86,0x48,(byte)0xce,0x3d,0x04,0x03,0x02}))
                :seq(der(6,new byte[]{0x2a,(byte)0x86,0x48,(byte)0x86,(byte)0xf7,0x0d,0x01,0x01,0x0b}),der(5,new byte[0]));
        byte[] name=new X500Principal("CN=Geo Remote Control Session").getEncoded();
        byte[] serial=new byte[16];RNG.nextBytes(serial);
        BigInteger serialNumber=new BigInteger(1,serial).add(BigInteger.ONE);
        // Critical basicConstraints (CA=false), keyUsage (digitalSignature).
        byte[] constraints=seq(der(6,new byte[]{0x55,0x1d,0x13}),der(1,new byte[]{(byte)0xff}),der(4,seq()));
        byte[] usage=seq(der(6,new byte[]{0x55,0x1d,0x0f}),der(1,new byte[]{(byte)0xff}),der(4,der(3,new byte[]{7,(byte)0x80})));
        byte[] tbs=seq(der(0xa0,der(2,new byte[]{2})),der(2,serialNumber.toByteArray()),signatureAlgorithm,
                name,seq(time(from),time(until)),name,pair.getPublic().getEncoded(),der(0xa3,seq(constraints,usage)));
        Signature signer=Signature.getInstance(ec?"SHA256withECDSA":"SHA256withRSA");
        signer.initSign(pair.getPrivate(),RNG);signer.update(tbs);
        byte[] sig=signer.sign();
        byte[] bits=new byte[sig.length+1];System.arraycopy(sig,0,bits,1,sig.length);
        byte[] encoded=seq(tbs,signatureAlgorithm,der(3,bits));
        return (X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(encoded));
    }
    private static byte[] time(long millis){
        SimpleDateFormat year=new SimpleDateFormat("yyyy",Locale.ROOT);year.setTimeZone(TimeZone.getTimeZone("UTC"));
        int y=Integer.parseInt(year.format(new Date(millis)));
        boolean utc=y>=1950&&y<=2049;
        SimpleDateFormat fmt=new SimpleDateFormat(utc?"yyMMddHHmmss'Z'":"yyyyMMddHHmmss'Z'",Locale.ROOT);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        return der(utc?0x17:0x18,fmt.format(new Date(millis)).getBytes(StandardCharsets.US_ASCII));
    }
    private static byte[] seq(byte[]...children){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(byte[] child:children)out.write(child,0,child.length);
        return der(0x30,out.toByteArray());
    }
    private static byte[] der(int tag,byte[] contents){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(tag);
        int n=contents.length;
        if(n<128)out.write(n);
        else{
            int count=0;for(int v=n;v!=0;v>>>=8)count++;
            out.write(0x80|count);for(int i=count-1;i>=0;i--)out.write((n>>>(8*i))&255);
        }
        out.write(contents,0,contents.length);return out.toByteArray();
    }
}
