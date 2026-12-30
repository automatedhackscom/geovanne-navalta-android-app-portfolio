package com.geo.remotecontrol;

import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.net.ssl.*;

/** A new, checked in-memory identity for every explicitly started invitation.
 * Recovery never weakens pinning or enables legacy TLS. */
final class Tls {
    record Profile(String algorithm,boolean tls12Only){
        String label(){return algorithm+" / "+(tls12Only?"TLS 1.2":"TLS 1.2/1.3");}
    }
    record HostIdentity(SSLContext context,String fingerprint,Profile profile,String testedProtocol){}
    private static final Profile[] PROFILES={
        new Profile("EC",false),new Profile("RSA",false),
        new Profile("RSA",true),new Profile("EC",true)
    };
    @FunctionalInterface interface Attempt {HostIdentity run(Profile profile)throws Exception;}
    static HostIdentity recover(BooleanSupplier stopped,Consumer<String> status,Consumer<String> trace)throws Exception{
        return recover(stopped,status,trace,Tls::attempt);
    }
    // Injectable attempt for regression tests of ordering and cancellation.
    static HostIdentity recover(BooleanSupplier stopped,Consumer<String> status,Consumer<String> trace,Attempt runner)throws Exception{
        Exception last=null;
        for(int i=0;i<PROFILES.length;i++){
            if(stopped.getAsBoolean())throw new CancellationException("Sharing stopped");
            Profile profile=PROFILES[i];
            status.accept("Secure TLS check "+(i+1)+"/"+PROFILES.length+" • "+profile.label());
            try{
                HostIdentity identity=runner.run(profile);
                if(stopped.getAsBoolean())throw new CancellationException("Sharing stopped");
                trace.accept("PASS "+profile.label()+" • "+identity.testedProtocol());
                return identity;
            }catch(CancellationException cancelled){throw cancelled;}
            catch(Exception failed){
                last=failed;
                trace.accept("FAIL "+profile.label()+" • "+ConnectionDiagnostics.describe(failed,"LOCAL_TLS"));
            }
        }
        throw new SSLException("All secure TLS profiles failed",last);
    }
    private static HostIdentity attempt(Profile profile)throws Exception{
        SessionIdentity.Identity identity=SessionIdentity.create(profile.algorithm());
        String tested= PinnedTransport.selfTest(identity.context(),identity.fingerprint(),profile.tls12Only());
        return new HostIdentity(identity.context(),identity.fingerprint(),profile,tested);
    }
    static SSLContext pinned(String pin)throws Exception{return PinnedTransport.pinned(pin);}
    static void modern(SSLSocket socket){PinnedTransport.modern(socket,false);}
    static void configureHost(SSLSocket socket,HostIdentity identity){PinnedTransport.modern(socket,identity.profile().tls12Only());}
}
