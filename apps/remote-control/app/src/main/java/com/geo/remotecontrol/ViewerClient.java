package com.geo.remotecontrol;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.ssl.*;

/** Viewer is foreground-only; activity closes it whenever it leaves the screen. */
final class ViewerClient {
    interface Events {
        void state(String value);
        void accepted(int mode);
        void inputResult(int result);
        void controlState(int state);
        void textState(int state);
        void appList(String[] labels);
        void sessionState(boolean paused,long seconds);
        void hintAcknowledged(String message);
        void frame(Bitmap bitmap);
        void stats(String value);
        void ended(String reason);
    }
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Protocol.Pairing pair;
    private final Events events;
    private final AtomicBoolean closed=new AtomicBoolean();
    private record RenderFrame(Bitmap bitmap,int epoch){}
    private final AtomicReference<RenderFrame> pendingBitmap=new AtomicReference<>();
    private final AtomicBoolean posted=new AtomicBoolean();
    private final ThreadPoolExecutor writer=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(12),new ThreadPoolExecutor.AbortPolicy());
    private final ScheduledExecutorService heartbeat=Executors.newSingleThreadScheduledExecutor();
    private volatile SSLSocket socket;
    private volatile Socket rawSocket;
    private volatile DataOutputStream out;
    private volatile boolean live,guidance,control,hostPaused;
    private volatile String[] appNames=new String[0];
    private volatile long lastRendered,lastControlStatus,lastTextStatus;
    private volatile int hostInputState=Protocol.INPUT_PAUSED,hostEpoch,lastRenderedEpoch,hostTextState=Protocol.INPUT_TEXT_UNAVAILABLE,textEpoch;
    private final AtomicBoolean inputPending=new AtomicBoolean();
    private final AtomicLong inputGeneration=new AtomicLong();
    ViewerClient(Protocol.Pairing pair,Events events){this.pair=pair;this.events=events;}
    boolean isLive(){return live&&!closed.get();}
    boolean canGuide(){return guidance&&isLive()&&!hostPaused;}
    boolean canControl(){return inputReadiness()==Protocol.INPUT_OK;}
    int currentEpoch(){return hostEpoch;}
    int inputReadiness(){
        if(!control||!isLive()||hostPaused)return Protocol.INPUT_PAUSED;
        if(inputPending.get())return Protocol.INPUT_BUSY;
        if(hostEpoch<=0||hostInputState!=Protocol.INPUT_OK)return hostInputState;
        long now=SystemClock.elapsedRealtime();
        if(lastRenderedEpoch!=hostEpoch||lastControlStatus<=0||now-lastControlStatus>2500||lastRendered<=0||now-lastRendered>=Protocol.FRAME_FRESH_MS)
            return Protocol.INPUT_STALE;
        return Protocol.INPUT_OK;
    }
    String[] approvedAppNames(){return appNames.clone();}
    int textReadiness(){
        if(!control||!isLive()||hostPaused)return Protocol.INPUT_PAUSED;
        if(inputPending.get())return Protocol.INPUT_BUSY;
        if(hostTextState!=Protocol.INPUT_OK)return hostTextState;
        long now=SystemClock.elapsedRealtime();
        if(textEpoch<=0||textEpoch!=hostEpoch||lastRenderedEpoch!=textEpoch||now-lastTextStatus>2500
                ||lastRendered<=0||now-lastRendered>=Protocol.FRAME_FRESH_MS)return Protocol.INPUT_STALE;
        return Protocol.INPUT_OK;
    }
    private void state(String value){main.post(()->{if(!closed.get())events.state(value);});}
    void start(){new Thread(this::read,"geo-viewer").start();}
    private void read(){
        String stage="TCP";
        try{
            state("Connecting securely…");
            stage="TLS";
            SSLSocket tls;
            try{tls=openPinned(false);}
            catch(SSLException first){
                String code=ConnectionDiagnostics.classify(first,"TLS").code();
                // Retry only before HELLO, using exactly the same QR fingerprint.
                // A pin/date failure is never retried or bypassed.
                if(closed.get()||(!code.equals("TLS_COMPAT")&&!code.equals("TLS_HANDSHAKE")&&!code.equals("TLS_AUTH")))throw first;
                state("Retrying secure TLS 1.2 with the same QR…");
                tls=openPinned(true);
            }
            if(closed.get()){ShareService.close(tls);return;}
            stage="PAIRING";
            DataInputStream in=new DataInputStream(new BufferedInputStream(tls.getInputStream()));
            out=new DataOutputStream(new BufferedOutputStream(tls.getOutputStream()));
            Protocol.write(out,Protocol.HELLO,Protocol.text(pair.token()));
            Protocol.Packet wait=Protocol.read(in);
            if(wait.type()!=Protocol.WAIT||wait.bytes().length!=0)throw new IOException("Invitation rejected");
            state("Waiting for approval on the host phone…");
            tls.setSoTimeout(72_000);
            Protocol.Packet response=Protocol.read(in);
            if(response.type()==Protocol.REJECT){end("Host declined or approval timed out.");return;}
            if(response.type()!=Protocol.ACCEPT||response.bytes().length!=1||
                    (response.bytes()[0]<0||response.bytes()[0]>2))throw new IOException("Invalid approval");
            int mode=response.bytes()[0];guidance=mode!=Protocol.VIEW;control=mode==Protocol.CONTROL;live=true;stage="SESSION";
            main.post(()->{if(!closed.get())events.accepted(mode);});
            tls.setSoTimeout(12_000);
            heartbeat.scheduleWithFixedDelay(()->send(Protocol.PING,new byte[0],false),0,3,TimeUnit.SECONDS);
            while(!closed.get()){
                Protocol.Packet p=Protocol.read(in);
                if(p.type()==Protocol.FRAME){decode(p.bytes());}
                else if(p.type()==Protocol.STATS&&p.bytes().length<=512){
                    String stats=Protocol.str(p.bytes());main.post(()->{if(!closed.get())events.stats(stats);});
                }else if(p.type()==Protocol.HINT_ACK){
                    int id=Protocol.validatedHint(p.bytes());
                    if(id<0||!guidance)throw new IOException("Invalid suggestion acknowledgment");
                    String note=Protocol.hintMessage(id);
                    main.post(()->{if(!closed.get())events.hintAcknowledged(note);});
                }else if(p.type()==Protocol.INPUT_ACK){
                    if(!control||!inputPending.compareAndSet(true,false))throw new IOException("Unexpected input response");
                    int result=p.bytes()[0];
                    main.post(()->{if(!closed.get())events.inputResult(result);});
                }else if(p.type()==Protocol.CONTROL_STATUS){
                    if(!control)throw new IOException("Unexpected control status");
                    int state=p.bytes()[4],epoch=Protocol.inputEpoch(p.bytes());
                    main.post(()->{if(!closed.get()){
                        hostEpoch=epoch;hostInputState=state;lastControlStatus=SystemClock.elapsedRealtime();events.controlState(state);
                    }});
                }else if(p.type()==Protocol.APP_LIST){
                    if(!control)throw new IOException("Unexpected app list");
                    String[] names=Protocol.decodeApps(p.bytes());if(names==null)throw new IOException("Invalid app list");
                    appNames=names;main.post(()->{if(!closed.get())events.appList(names.clone());});
                }else if(p.type()==Protocol.TEXT_STATUS){
                    if(!control)throw new IOException("Unexpected text status");
                    int state=p.bytes()[4],epoch=Protocol.inputEpoch(p.bytes());
                    main.post(()->{if(!closed.get()){
                        textEpoch=epoch;hostTextState=state;lastTextStatus=SystemClock.elapsedRealtime();events.textState(state);
                    }});
                }else if(p.type()==Protocol.SESSION_STATE){
                    boolean pause=p.bytes()[0]==Protocol.SESSION_PAUSED;long seconds=Protocol.sessionSeconds(p.bytes());
                    hostPaused=pause;
                    if(pause){
                        RenderFrame pending=pendingBitmap.getAndSet(null);if(pending!=null)pending.bitmap().recycle();
                    }
                    main.post(()->{if(!closed.get()){
                        if(pause){lastRendered=0;lastRenderedEpoch=0;}
                        events.sessionState(pause,seconds);
                    }});
                }else if(p.type()==Protocol.END){end("Host ended the session.");return;}
                else throw new IOException("Unexpected host message");
            }
        }catch(Exception e){
            if(!closed.get())end(ConnectionDiagnostics.describe(e,stage));
        }
    }
    private SSLSocket openPinned(boolean tls12Only)throws Exception{
        Socket raw=new Socket();rawSocket=raw;
        SSLSocket tls=null;boolean success=false;
        try{
            if(closed.get())throw new IOException("Viewer closed");
            raw.connect(new InetSocketAddress(pair.ip(),pair.port()),8000);raw.setSoTimeout(8000);
            tls=(SSLSocket)Tls.pinned(pair.fingerprint()).getSocketFactory().createSocket(raw,pair.ip(),pair.port(),true);
            socket=tls;
            if(closed.get())throw new IOException("Viewer closed");
            tls.setUseClientMode(true);tls.setSoTimeout(8000);
            PinnedTransport.modern(tls,tls12Only);tls.setTcpNoDelay(true);
            tls.startHandshake();PinnedTransport.validateNegotiated(tls);
            success=true;return tls;
        }finally{if(!success){ShareService.close(raw);ShareService.close(tls);}}
    }
    private void decode(byte[] bytes)throws IOException{
        if(bytes.length<=12)throw new IOException("Invalid frame");
        DataInputStream d=new DataInputStream(new ByteArrayInputStream(bytes));
        int epoch=d.readInt(),w=d.readInt(),h=d.readInt();
        if(epoch<=0||w<1||h<1||w>1920||h>1920)throw new IOException("Invalid image size");
        BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,12,bytes.length-12,options);
        if(options.outWidth!=w||options.outHeight!=h)throw new IOException("Frame dimensions do not match");
        options.inJustDecodeBounds=false;
        Bitmap image=BitmapFactory.decodeByteArray(bytes,12,bytes.length-12,options);
        if(image==null)throw new IOException("Invalid image");
        if(closed.get()||hostPaused){image.recycle();return;}
        RenderFrame previous=pendingBitmap.getAndSet(new RenderFrame(image,epoch));
        if(previous!=null)previous.bitmap().recycle();
        dispatchFrame();
    }
    private void dispatchFrame(){
        if(!posted.compareAndSet(false,true))return;
        main.post(()->{
            RenderFrame f=pendingBitmap.getAndSet(null);
            if(f!=null){if(closed.get()||hostPaused)f.bitmap().recycle();else {lastRenderedEpoch=f.epoch();lastRendered=SystemClock.elapsedRealtime();events.frame(f.bitmap());}}
            posted.set(false);
            if(pendingBitmap.get()!=null)dispatchFrame();
        });
    }
    private void send(int type,byte[] payload,boolean requiresGuidance){
        if(!isLive()||(requiresGuidance&&!canGuide()))return;
        try{writer.execute(()->{
            if(closed.get()||(requiresGuidance&&!canGuide()))return;
            try{Protocol.write(out,type,payload);}catch(Exception e){end("Connection lost.");}
        });}catch(RejectedExecutionException ignored){}
    }
    void suggest(int id){
        if(Protocol.hintMessage(id)!=null)send(Protocol.HINT,new byte[]{(byte)id},true);
    }
    private int input(int type,byte[] payload){
        int ready=type==Protocol.TEXT_INPUT?textReadiness():inputReadiness();
        if(ready!=Protocol.INPUT_OK)return ready;
        if(!Protocol.validPayload(type,payload))return Protocol.INPUT_INVALID;
        if(!inputPending.compareAndSet(false,true))return Protocol.INPUT_BUSY;
        long generation=inputGeneration.incrementAndGet();
        try{writer.execute(()->{
            if(closed.get()||!control||inputGeneration.get()!=generation)return;
            if(hostPaused||Protocol.inputEpoch(payload)!=hostEpoch){inputPending.set(false);main.post(()->{if(!closed.get())events.inputResult(Protocol.INPUT_SCOPE);});return;}
            try{Protocol.write(out,type,payload);}catch(Exception e){end("Input connection lost.");}
        });}catch(RejectedExecutionException ignored){inputPending.set(false);return Protocol.INPUT_SCREEN;}
        // One in-flight request, no buffered gesture replay after timeout.
        try{heartbeat.schedule(()->{if(inputPending.get()&&inputGeneration.get()==generation)end("Input response timed out. Reconnect with local approval.");},4,TimeUnit.SECONDS);}catch(RejectedExecutionException ignored){}
        return Protocol.INPUT_OK;
    }
    int gesture(Protocol.Gesture g,boolean doubleTap,int expectedEpoch){
        if(expectedEpoch!=hostEpoch)return Protocol.INPUT_SCOPE;
        return g!=null&&g.valid()?input(doubleTap?Protocol.DOUBLE_TAP:Protocol.INPUT,Protocol.epochPayload(expectedEpoch,g.encode())):Protocol.INPUT_INVALID;
    }
    int navigate(int id){return id==1||id==2?input(Protocol.NAV,Protocol.epochPayload(hostEpoch,new byte[]{(byte)id})):Protocol.INPUT_INVALID;}
    int launchApp(int index){
        if(index<0||index>=appNames.length)return Protocol.INPUT_INVALID;
        return input(Protocol.APP_SWITCH,Protocol.epochPayload(hostEpoch,new byte[]{(byte)index}));
    }
    int typeText(String text,int expectedEpoch){
        if(expectedEpoch!=hostEpoch)return Protocol.INPUT_SCOPE;
        if(text==null||text.length()>Protocol.MAX_TEXT_BYTES)return Protocol.INPUT_INVALID;
        return input(Protocol.TEXT_INPUT,Protocol.textInput(expectedEpoch,text));
    }
    int deleteText(boolean forward,int expectedEpoch){
        if(expectedEpoch!=hostEpoch)return Protocol.INPUT_SCOPE;
        return input(Protocol.TEXT_INPUT,Protocol.epochPayload(expectedEpoch,new byte[]{(byte)(forward?2:1)}));
    }
    void quality(int level){send(Protocol.QUALITY,new byte[]{(byte)level},false);}
    void end(String reason){
        if(!closed.compareAndSet(false,true))return;
        live=false;guidance=false;control=false;inputPending.set(false);
        SSLSocket tls=socket;Socket raw=rawSocket;
        writer.shutdownNow();heartbeat.shutdownNow();
        new Thread(()->{ShareService.close(raw);ShareService.close(tls);},"geo-viewer-close").start();
        RenderFrame pending=pendingBitmap.getAndSet(null);if(pending!=null)pending.bitmap().recycle();
        main.post(()->events.ended(reason));
    }
}
