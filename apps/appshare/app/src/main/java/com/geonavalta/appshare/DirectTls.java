package com.geonavalta.appshare;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.math.BigInteger;
import java.net.Socket;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;

final class DirectTls implements AutoCloseable {
    final String alias,fingerprint;
    final SSLContext context;
    DirectTls()throws Exception{
        alias="geo_direct_"+UUID.randomUUID();
        try{
            KeyPairGenerator gen=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,"AndroidKeyStore");
            long now=System.currentTimeMillis();
            gen.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                .setCertificateSubject(new X500Principal("CN=GeoAppShare Direct"))
                .setCertificateSerialNumber(BigInteger.ONE)
                .setCertificateNotBefore(new Date(now-3600000L))
                .setCertificateNotAfter(new Date(now+86400000L)).build());
            gen.generateKeyPair();
            KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
            PrivateKey key=(PrivateKey)ks.getKey(alias,null);
            X509Certificate cert=(X509Certificate)ks.getCertificate(alias);
            fingerprint=DirectWire.hex(DirectWire.digest().digest(cert.getEncoded()));
            X509ExtendedKeyManager manager=new X509ExtendedKeyManager(){
                public String[] getClientAliases(String t,Principal[] i){return null;}
                public String chooseClientAlias(String[] t,Principal[] i,Socket s){return null;}
                public String[] getServerAliases(String t,Principal[] i){return "RSA".equalsIgnoreCase(t)?new String[]{alias}:null;}
                public String chooseServerAlias(String t,Principal[] i,Socket s){return "RSA".equalsIgnoreCase(t)?alias:null;}
                public String chooseEngineServerAlias(String t,Principal[] i,SSLEngine e){return chooseServerAlias(t,i,null);}
                public X509Certificate[] getCertificateChain(String a){return alias.equals(a)?new X509Certificate[]{cert}:null;}
                public PrivateKey getPrivateKey(String a){return alias.equals(a)?key:null;}
            };
            context=SSLContext.getInstance("TLS");
            context.init(new KeyManager[]{manager},null,new SecureRandom());
        }catch(Exception e){close();throw e;}
    }
    @Override public void close(){
        try{KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(alias);}catch(Exception ignored){}
    }
}
