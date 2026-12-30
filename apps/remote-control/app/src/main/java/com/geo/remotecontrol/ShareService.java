package com.geo.remotecontrol;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.Display;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.ssl.*;

/** One-time, explicitly approved host. Never auto-starts or resumes after disconnection. */
public final class ShareService extends Service {
    static final String STOP="com.geo.remotecontrol.STOP";
    static volatile ShareService current;
    static volatile String lastStatus="Ready to share";
    static volatile String tlsReport="No host TLS test has run yet.";
    private static final String CHANNEL="geo_active_share";
    private final AtomicBoolean ended=new AtomicBoolean();
    private final AtomicReference<byte[]> latest=new AtomicReference<>();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final CountDownLatch decision=new CountDownLatch(1);
    private volatile boolean accepted,guidance,streaming,pending,control,multi,textAllowed,paused;
    private volatile String[] approvedApps=new String[0];
    private volatile long requestedDuration=SessionWindow.DEFAULT,sessionStarted,renewAt,pauseUntil;
    private volatile String pauseReason="";
    private volatile String controlPackage="";
    private volatile long lastInput,lastPing,lastUsableFrame,scopeApprovedAt;
    private final AtomicBoolean inputBusy=new AtomicBoolean();
    private final AtomicInteger controlEpoch=new AtomicInteger(1);
    private volatile String invitation="",peer="",lastHintText="";
    private volatile String status="Preparing encrypted invitation…";
    private volatile long inviteExpires,approvalExpires,sessionExpires,lastHint;
    private volatile int sourceW,sourceH,sourceRotation,lastUsableEpoch;
    private volatile int quality=60,fps=8;
    private volatile SSLServerSocket server;
    private volatile SSLSocket client,handshaking;
    private MediaProjection projection;
    private HandlerThread captureThread;
    private ImageReader reader;
    private VirtualDisplay virtual;
    private long lastFrame;
    private boolean lockRegistered;
    private final Runnable sessionWatchdog=new Runnable(){
        @Override public void run(){
            if(!sharing())return;
            long now=SystemClock.elapsedRealtime();
            if(now>=sessionExpires){end("Session duration reached.");return;}
            if(!visibleNotification()||!geometryValid()){end("Display changed or notification unavailable.");return;}
            if(paused&&now>=pauseUntil){end("Local confirmation timed out.");return;}
            if(isPaused()&&!paused)pauseSession(isLocked()?"Screen locked — no screen or input.":"Local attendance confirmation due.");
            main.postDelayed(this,1000);
        }
    };
    private final BroadcastReceiver locked=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){if(streaming)pauseSession("Screen locked — no screen or input.");else end("Screen locked before approval.");}
    };
    private final MediaProjection.Callback projectionCallback=new MediaProjection.Callback(){
        @Override public void onStop(){end("Android stopped screen sharing. Unlock locally and start a fresh QR session.");}
        @Override public void onCapturedContentResize(int w,int h){
            if(streaming&&(w!=sourceW||h!=sourceH))end("Display size changed. Start a new session.");
        }
    };
    String invite(){return invitation;}
    String status(){return status;}
    String peer(){return peer;}
    boolean awaiting(){return pending&&!ended.get();}
    boolean sharing(){return streaming&&!ended.get();}
    boolean guidanceRequested(){return guidance;}
    boolean controlRequested(){return control;}
    String controlPackage(){return controlPackage;}
    boolean multiRequested(){return multi;}
    boolean textRequested(){return textAllowed;}
    String[] approvedApps(){return approvedApps.clone();}
    boolean permitsApp(String pkg){
        if(pkg==null||!ControlService.eligible(pkg,getPackageName()))return false;
        for(String allowed:approvedApps)if(pkg.equals(allowed))return true;
        return false;
    }
    String approvedDescription(){return String.join(", ",approvedApps);}
    boolean isPaused(){return paused||isLocked()||(streaming&&SystemClock.elapsedRealtime()>=renewAt);}
    boolean canResume(){long now=SystemClock.elapsedRealtime();return sharing()&&paused&&!isLocked()&&now<sessionExpires&&now<pauseUntil&&visibleNotification()&&(!control||ControlService.enabled());}
    long configuredDuration(){return requestedDuration;}
    String approvedAtIndex(int index){String[] list=approvedApps;return multi&&index>=0&&index<list.length?list[index]:null;}
    String[] approvedAppLabels(){
        if(!multi)return new String[0];
        String[] list=approvedApps.clone();
        for(int i=0;i<list.length;i++){
            String pkg=list[i],name=pkg;
            try{name=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception ignored){}
            if(!Protocol.safeLabel(name))name=pkg.length()<=80?pkg:"Approved app "+(i+1);
            list[i]=name;
        }
        return list;
    }
    // Local Activity buttons only. Long sessions are periodically reauthorized; this never resumes a pause.
    boolean adjustDuration(long duration){
        if(Looper.myLooper()!=Looper.getMainLooper()||!sharing()||isLocked()||!visibleNotification()||!SessionWindow.valid(duration))return false;
        long now=SystemClock.elapsedRealtime();if(now>=sessionExpires)return false;
        long deadline=SessionWindow.deadline(sessionStarted,now,duration);if(deadline<=now)return false;
        requestedDuration=duration;sessionExpires=deadline;return true;
    }
    private void pauseSession(String reason){
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->pauseSession(reason));return;}
        if(!sharing()||paused||ended.get())return;
        pauseReason=reason;pauseUntil=Math.min(sessionExpires,SystemClock.elapsedRealtime()+SessionWindow.LOCK_GRACE);paused=true;
        scopeChanged();ControlService.setTextEnabled(false);
        status="Paused • "+reason+" Open Geo on host to resume.";
        updateNotification(status,true);
    }
    boolean resumeLocally(){
        if(Looper.myLooper()!=Looper.getMainLooper()||!canResume())return false;
        long now=SystemClock.elapsedRealtime();renewAt=Math.min(sessionExpires,now+SessionWindow.RENEW);
        scopeApprovedAt=now;scopeChanged();pauseUntil=0;paused=false;pauseReason="";
        ControlService.setTextEnabled(textAllowed);status=control?"Live • authorized remote input":"Live • screen sharing";
        updateNotification("Session locally renewed — tap Stop to revoke",true);return true;
    }
    int inputEpoch(){return controlEpoch.get();}
    void scopeChanged(){controlEpoch.incrementAndGet();lastUsableFrame=0;latest.set(null);}
    boolean invitationReady(){return !invitation.isEmpty()&&!ended.get();}
    // Called exclusively from a visible host activity after a local app-selection confirmation.
    boolean changeApprovedApp(String pkg){
        if(Looper.myLooper()!=Looper.getMainLooper()||!sharing()||!accepted||!control||!ControlService.enabled()
                ||isLocked()||!visibleNotification()||inputBusy.get()
                ||isPaused()||multi||!ControlService.eligible(pkg,getPackageName()))return false;
        scopeApprovedAt=SystemClock.elapsedRealtime();scopeChanged();controlPackage=pkg;approvedApps=new String[]{pkg};
        updateNotification("REMOTE INPUT approved only in "+pkg+" — tap Stop to revoke",true);
        return true;
    }
    String hint(){return lastHintText;}
    long secondsRemaining(){long end=streaming?sessionExpires:pending?approvalExpires:inviteExpires;return (Math.max(0,end-SystemClock.elapsedRealtime())+999)/1000;}
    boolean isEnded(){return ended.get();}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i==null||STOP.equals(i.getAction())){end("Sharing stopped locally.");return START_NOT_STICKY;}
        if(current==this&&!ended.get())return START_NOT_STICKY;
        current=this;
        tlsReport="Geo Remote Control 1.2.5 • host TLS preflight";
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Active screen sharing",NotificationManager.IMPORTANCE_HIGH));
            if(!visibleNotification())throw new IllegalStateException("Enable notifications before sharing.");
            Notification n=notification("Waiting for a trusted device",false);
            if(Build.VERSION.SDK_INT>=29)startForeground(71,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(71,n);
            if(isLocked())throw new IllegalStateException("Unlock the phone first.");
            guidance=i.getBooleanExtra("guidance",false);
            control=i.getBooleanExtra("control",false);
            requestedDuration=i.getLongExtra("duration",SessionWindow.DEFAULT);
            if(!SessionWindow.valid(requestedDuration))throw new IllegalArgumentException("Invalid session duration");
            multi=control&&i.getBooleanExtra("multi",false);
            textAllowed=control&&Build.VERSION.SDK_INT>=33&&i.getBooleanExtra("textAllowed",false);
            if(control){
                String[] apps=i.getStringArrayExtra("approvedApps");
                if(apps==null||apps.length<1||apps.length>Protocol.MAX_APPS||(multi&&apps.length<2)||(!multi&&apps.length!=1))
                    throw new IllegalStateException("Select eligible local apps first");
                java.util.LinkedHashSet<String> unique=new java.util.LinkedHashSet<>();
                for(String pkg:apps){
                    if(!ControlService.eligible(pkg,getPackageName())||getPackageManager().getLaunchIntentForPackage(pkg)==null||!unique.add(pkg))
                        throw new IllegalStateException("Invalid locally selected app");
                }
                approvedApps=apps.clone();controlPackage=apps[0];
                if(!ControlService.enabled())throw new IllegalStateException("Enable Accessibility first");
            }
            String ip=i.getStringExtra("ip");
            if(!Protocol.allowedIp(ip))throw new IllegalArgumentException("Invalid private network address.");
            Intent data=Build.VERSION.SDK_INT>=33?i.getParcelableExtra("permission",Intent.class):i.getParcelableExtra("permission");
            if(data==null)throw new IllegalStateException("No screen sharing permission.");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra("result",0),data);
            if(projection==null)throw new IllegalStateException("Screen sharing permission expired.");
            projection.registerCallback(projectionCallback,main);
            IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(locked,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(locked,f);
            lockRegistered=true;
            // Countdown begins only when a fresh QR is published, after TLS preflight.
            new Thread(()->serve(ip),"geo-host").start();
        }catch(Exception e){end("Could not start sharing: "+safe(e));}
        return START_NOT_STICKY;
    }
    private Notification notification(String text,boolean active){
        Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent launch=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent stop=new Intent(this,ShareService.class).setAction(STOP);
        PendingIntent stopPi=PendingIntent.getService(this,1,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_app)
                .setContentTitle(active?(paused?"Geo Remote Control • PAUSED":control?"Geo Remote Control • REMOTE INPUT ACTIVE":"Geo Remote Control • sharing screen"):"Geo Remote Control • invitation")
                .setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(launch).setOngoing(true).setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel,"STOP SHARING",stopPi).build();
    }
    private void updateNotification(String text,boolean active){
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->updateNotification(text,active));return;}
        if(current==this&&!ended.get())getSystemService(NotificationManager.class).notify(71,notification(text,active));
    }
    private void serve(String ip){
        try{
            Tls.HostIdentity identity=Tls.recover(ended::get,step->{if(!ended.get())status=step;},line->{
                if(!ended.get()){tlsReport=tlsReport+"\n"+line;History.save(this,"TLS",line);}
            });
            if(ended.get())return;
            SSLServerSocket ss=(SSLServerSocket)identity.context().getServerSocketFactory().createServerSocket();
            server=ss;
            if(ended.get()){close(ss);return;}
            ss.bind(new InetSocketAddress(ip,0));
            ss.setSoTimeout(1000);
            String token=Protocol.randomToken();
            if(ended.get()){close(ss);return;}
            inviteExpires=SystemClock.elapsedRealtime()+Protocol.INVITATION_MS;
            main.postDelayed(()->{if(!accepted&&!streaming&&!ended.get())end("Invitation expired.");},Protocol.INVITATION_MS);
            invitation=new Protocol.Pairing(ip,ss.getLocalPort(),identity.fingerprint(),token).encode();
            status="QR ready • security check passed ("+identity.testedProtocol()+")";
            int failures=0;
            while(!ended.get()&&SystemClock.elapsedRealtime()<inviteExpires){
                SSLSocket sock;
                try{sock=(SSLSocket)ss.accept();}catch(SocketTimeoutException timeout){continue;}
                handshaking=sock;
                if(ended.get()){close(sock);return;}
                try{
                    sock.setUseClientMode(false);Tls.configureHost(sock,identity);sock.setSoTimeout(8000);sock.setTcpNoDelay(true);sock.startHandshake();PinnedTransport.validateNegotiated(sock);
                    DataInputStream in=new DataInputStream(new BufferedInputStream(sock.getInputStream()));
                    DataOutputStream out=new DataOutputStream(new BufferedOutputStream(sock.getOutputStream()));
                    Protocol.Packet hello=Protocol.read(in);
                    if(SystemClock.elapsedRealtime()>=inviteExpires||hello.type()!=Protocol.HELLO||hello.bytes().length!=32||!Protocol.same(token,Protocol.str(hello.bytes())))
                        throw new IOException("Unauthorized invitation");
                    client=sock;handshaking=null;
                    // One valid use only. Further connections are never accepted.
                    close(ss);server=null;invitation="";PairingQr.purgeAll(this);
                    peer=sock.getInetAddress().getHostAddress();
                    approvalExpires=Math.min(inviteExpires,SystemClock.elapsedRealtime()+60_000);
                    pending=true;status="Device requesting access: "+peer;
                    Protocol.write(out,Protocol.WAIT,new byte[0]);
                    updateNotification("Open Geo Remote Control to approve or reject",false);
                    long remaining=Math.max(1,approvalExpires-SystemClock.elapsedRealtime());
                    if(!decision.await(remaining,TimeUnit.MILLISECONDS)||!accepted||ended.get()||isLocked()){
                        if(!ended.get())try{Protocol.write(out,Protocol.REJECT,Protocol.text("Host declined or approval timed out."));}catch(IOException ignored){}
                        end("Connection declined or timed out.");return;
                    }
                    pending=false;sessionStarted=SystemClock.elapsedRealtime();sessionExpires=SessionWindow.deadline(sessionStarted,sessionStarted,requestedDuration);renewAt=Math.min(sessionExpires,sessionStarted+SessionWindow.RENEW);
                    startCapture();
                    if(ended.get())return;
                    lastPing=SystemClock.elapsedRealtime();
                    Protocol.write(out,Protocol.ACCEPT,new byte[]{(byte)(control?Protocol.CONTROL:guidance?Protocol.GUIDE:Protocol.VIEW)});
                    streaming=true;status=control?"Live • authorized remote control":guidance?"Live • guided assistance":"Live • view only";
                    main.post(()->{
                        if(!sharing())return;
                        main.post(sessionWatchdog);
                        if(isPaused())return;
                        ControlService.setTextEnabled(textAllowed);
                        updateNotification(control?"REMOTE INPUT ACTIVE in approved apps — tap Stop to revoke":"Remote device connected — tap Stop to end",true);
                    });
                    if(control)Protocol.write(out,Protocol.APP_LIST,Protocol.appList(approvedAppLabels()));
                    sock.setSoTimeout(12_000);
                    new Thread(()->sendFrames(out),"geo-frames-out").start();
                    readCommands(in,out);
                    return;
                }catch(Exception e){
                    close(sock);handshaking=null;
                    if(client==sock){end("Session ended: "+ConnectionDiagnostics.describe(e,"SESSION"));return;}
                    String diagnostic=ConnectionDiagnostics.describe(e,"PAIRING");
                    status="QR waiting • "+diagnostic;
                    if(++failures>=5){end("Too many unsuccessful attempts. "+diagnostic);return;}
                }
            }
            end("Invitation expired.");
        }catch(Exception e){
            if(!ended.get())end("Host unavailable: "+ConnectionDiagnostics.describe(e,"HOST_SETUP")+" • Open TLS diagnostics or retry sharing.");
        }
    }
    void approve(boolean allow){
        if(!awaiting())return;
        accepted=allow&&!isLocked()&&SystemClock.elapsedRealtime()<approvalExpires&&visibleNotification()&&(!control||ControlService.enabled());
        pending=false;
        if(accepted){scopeApprovedAt=SystemClock.elapsedRealtime();status="Starting live stream…";}
        decision.countDown();
        if(!accepted)status="Request rejected";
    }
    private void startCapture() throws Exception{
        CountDownLatch ready=new CountDownLatch(1);
        AtomicReference<Exception> error=new AtomicReference<>();
        main.post(()->{
            try{
                if(ended.get()||isLocked())throw new IllegalStateException("Screen unavailable.");
                int[] size=displaySize();sourceW=size[0];sourceH=size[1];sourceRotation=size[2];
                if(sourceW<1||sourceH<1)throw new IllegalStateException("Display unavailable.");
                float scale=Math.min(1f,1280f/Math.max(sourceW,sourceH));
                int w=Math.max(2,Math.round(sourceW*scale)),h=Math.max(2,Math.round(sourceH*scale));
                captureThread=new HandlerThread("geo-capture");captureThread.start();
                Handler capture=new Handler(captureThread.getLooper());
                reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
                reader.setOnImageAvailableListener(r->capture(r,w,h),capture);
                int dpi=getResources().getDisplayMetrics().densityDpi;
                virtual=projection.createVirtualDisplay("Geo approved screen share",w,h,dpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,capture);
                if(virtual==null)throw new IllegalStateException("Screen capture unavailable.");
            }catch(Exception e){error.set(e);}
            finally{ready.countDown();}
        });
        if(!ready.await(8,TimeUnit.SECONDS))throw new IOException("Capture timed out");
        if(error.get()!=null)throw error.get();
    }
    private void capture(ImageReader r,int w,int h){
        Bitmap padded=null,bitmap=null;
        try(Image image=r.acquireLatestImage()){
            if(image==null||ended.get()||!streaming)return;
            if(!geometryValid()||!visibleNotification()){end("Display changed or notification disabled. Start a new session.");return;}
            if(isPaused()){if(isLocked())pauseSession("Screen locked — no screen or input.");return;}
            long now=SystemClock.elapsedRealtime();int frameEpoch=inputEpoch();
            if(now-lastFrame<1000/Math.max(1,fps))return;
            lastFrame=now;
            Image.Plane plane=image.getPlanes()[0];
            int pixel=plane.getPixelStride(),row=plane.getRowStride();
            if(pixel!=4||row%4!=0||row/4<w)return;
            padded=Bitmap.createBitmap(row/4,h,Bitmap.Config.ARGB_8888);
            // Some implementations omit padding after the final row. Copy only valid RGBA rows.
            java.nio.ByteBuffer src=plane.getBuffer();src.rewind();
            if(src.remaining()>=padded.getByteCount())padded.copyPixelsFromBuffer(src);
            else{
                java.nio.ByteBuffer compact=java.nio.ByteBuffer.allocate(w*h*4);
                for(int y=0;y<h;y++){
                    int off=y*row;if(off+w*4>src.limit())return;
                    java.nio.ByteBuffer slice=src.duplicate();slice.position(off);slice.limit(off+w*4);compact.put(slice);
                }
                compact.flip();padded.recycle();padded=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                padded.copyPixelsFromBuffer(compact);
            }
            bitmap=Bitmap.createBitmap(padded,0,0,w,h);
            // Fail closed on blank/protected-looking captures. This is not a
            // reliable detector of every protected window or sensitive region.
            boolean nonblank=false;
            for(int sy=1;sy<24&&!nonblank;sy++)for(int sx=1;sx<24;sx++){
                int pixelColor=bitmap.getPixel(Math.min(w-1,w*sx/24),Math.min(h-1,h*sy/24));
                if((Color.red(pixelColor)+Color.green(pixelColor)+Color.blue(pixelColor))>45){nonblank=true;break;}
            }
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            if(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,bytes)&&frameEpoch==inputEpoch()&&!isPaused()&&!ended.get()){
                latest.set(Protocol.frame(w,h,bytes.toByteArray(),frameEpoch));
                lastUsableEpoch=frameEpoch;
                lastUsableFrame=nonblank?now:0;
            }
        }catch(Exception ignored){}
        finally{if(bitmap!=null&&bitmap!=padded)bitmap.recycle();if(padded!=null&&!padded.isRecycled())padded.recycle();}
    }
    private void sendFrames(DataOutputStream out){
        long lastStats=0,lastControlStatus=0,lastSessionState=0;boolean lastPaused=false;
        try{
            while(!ended.get()&&streaming){
                if(!geometryValid()||!visibleNotification()){end("Display changed or notification disabled. Start a new session.");return;}
                long now=SystemClock.elapsedRealtime();
                if(now>=sessionExpires){end("Session duration reached.");return;}
                if(paused&&now>=pauseUntil){end("Local confirmation timed out.");return;}
                boolean hold=isPaused();
                if(hold&&!paused)pauseSession(isLocked()?"Screen locked — no screen or input.":"Local attendance confirmation due.");
                if(now-lastSessionState>=1000||hold!=lastPaused){
                    lastSessionState=now;lastPaused=hold;
                    Protocol.write(out,Protocol.SESSION_STATE,Protocol.sessionState(hold,secondsRemaining()));
                }
                byte[] frame=latest.getAndSet(null);
                if(!hold&&frame!=null&&!isPaused())Protocol.write(out,Protocol.FRAME,frame);
                if(control&&now-lastControlStatus>=500){
                    lastControlStatus=now;
                    int revision=inputEpoch(),readiness=controlReadiness();
                    if(revision!=inputEpoch())readiness=Protocol.INPUT_SCOPE;
                    Protocol.write(out,Protocol.CONTROL_STATUS,Protocol.epochPayload(revision,new byte[]{(byte)readiness}));
                    int textState=textReadiness();if(revision!=inputEpoch())textState=Protocol.INPUT_SCOPE;
                    Protocol.write(out,Protocol.TEXT_STATUS,Protocol.epochPayload(revision,new byte[]{(byte)textState}));
                }
                if(now-lastStats>=2000){
                    lastStats=now;
                    BatteryManager b=getSystemService(BatteryManager.class);
                    int battery=b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                    android.os.StatFs fs=new android.os.StatFs(getFilesDir().getAbsolutePath());
                    long free=fs.getAvailableBytes()/1024/1024;
                    String stats="Battery "+(battery>=0&&battery<=100?battery+"%":"unknown")+" • Free storage "+free+" MB • "+fps+" fps limit";
                    Protocol.write(out,Protocol.STATS,Protocol.text(stats));
                }
                Thread.sleep(25);
            }
        }catch(Exception e){end("Connection lost.");}
    }
    private void readCommands(DataInputStream in,DataOutputStream out)throws Exception{
        while(!ended.get()&&streaming){
            Protocol.Packet p=Protocol.read(in);
            byte[] data=p.bytes();
            if(p.type()==Protocol.END&&data.length==0){end("Viewer disconnected.");return;}
            if(p.type()==Protocol.PING&&data.length==0){lastPing=SystemClock.elapsedRealtime();continue;}
            if(p.type()==Protocol.INPUT||p.type()==Protocol.NAV||p.type()==Protocol.DOUBLE_TAP||p.type()==Protocol.APP_SWITCH||p.type()==Protocol.TEXT_INPUT){
                if(!control)throw new IOException("Input was not approved");
                long now=SystemClock.elapsedRealtime();
                int expectedEpoch=Protocol.inputEpoch(data);
                int readiness=expectedEpoch!=inputEpoch()?Protocol.INPUT_SCOPE:(p.type()==Protocol.TEXT_INPUT?textReadiness():controlReadiness());
                if(readiness!=Protocol.INPUT_OK){Protocol.write(out,Protocol.INPUT_ACK,new byte[]{(byte)readiness});continue;}
                if(now-lastInput<125||!inputBusy.compareAndSet(false,true)){
                    Protocol.write(out,Protocol.INPUT_ACK,new byte[]{(byte)Protocol.INPUT_BUSY});continue;
                }
                lastInput=now;
                Protocol.Gesture gesture=(p.type()==Protocol.INPUT||p.type()==Protocol.DOUBLE_TAP)?Protocol.inputGesture(data):null;
                int nav=p.type()==Protocol.NAV?data[4]:0;
                // Callback never writes on the UI thread; the host read loop owns the acknowledgement.
                CountDownLatch completion=new CountDownLatch(1);
                AtomicInteger result=new AtomicInteger(Protocol.INPUT_CANCELLED);
                java.util.function.Consumer<Integer> reply=code->{result.set(code);completion.countDown();};
                if(p.type()==Protocol.TEXT_INPUT)ControlService.executeText(this,data,expectedEpoch,reply);
                else if(p.type()==Protocol.APP_SWITCH)ControlService.launchApproved(this,data[4]&255,expectedEpoch,reply);
                else ControlService.execute(this,gesture,nav,p.type()==Protocol.DOUBLE_TAP,expectedEpoch,reply);
                boolean completed=completion.await(2000,TimeUnit.MILLISECONDS);
                inputBusy.set(false);
                if(!completed){end("Input timed out; start a new session.");return;}
                if(ended.get())return;
                Protocol.write(out,Protocol.INPUT_ACK,new byte[]{(byte)result.get()});
                continue;
            }
            if(p.type()==Protocol.QUALITY&&data.length==1){
                switch(data[0]){case 0:quality=40;fps=4;break;case 1:quality=60;fps=8;break;case 2:quality=78;fps=12;break;default:throw new IOException("Invalid quality profile");}
                continue;
            }
            if(p.type()!=Protocol.HINT)throw new IOException("Unexpected message");
            int hintId=Protocol.validatedHint(data);
            if(hintId<0)throw new IOException("Invalid suggestion");
            long now=SystemClock.elapsedRealtime();
            // A suggestion is a fixed text label only. It never invokes any device action.
            if(!mayGuide()||now-lastHint<2500)continue;
            lastHint=now;
            lastHintText=Protocol.hintMessage(hintId);
            String note=lastHintText;
            if(!mayGuide())continue;
            updateNotification("YOU control your phone. Viewer suggests: "+note,true);
            Protocol.write(out,Protocol.HINT_ACK,new byte[]{(byte)hintId});

        }
    }
    int[] displaySize(){
        Display display=getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        DisplayMetrics m=new DisplayMetrics();
        if(display==null)return new int[]{0,0,-1};display.getRealMetrics(m);
        return new int[]{m.widthPixels,m.heightPixels,display.getRotation()};
    }
    private boolean geometryValid(){int[] size=displaySize();return size[0]==sourceW&&size[1]==sourceH&&size[2]==sourceRotation;}
    private boolean visibleNotification(){
        NotificationManager n=getSystemService(NotificationManager.class);
        NotificationChannel c=n.getNotificationChannel(CHANNEL);
        return n.areNotificationsEnabled()&&c!=null&&c.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    private boolean isLocked(){
        KeyguardManager k=getSystemService(KeyguardManager.class);
        PowerManager p=getSystemService(PowerManager.class);
        return k.isKeyguardLocked()||!p.isInteractive();
    }
    private int baseInputReadiness(){
        if(current!=this||ended.get()||!streaming||!accepted||!control||isPaused())return Protocol.INPUT_PAUSED;
        if(!ControlService.enabled())return Protocol.INPUT_SERVICE;
        long now=SystemClock.elapsedRealtime();
        if(now>=sessionExpires||now-lastPing>=9000||isLocked()||!geometryValid()||!visibleNotification())return Protocol.INPUT_SCREEN;
        return Protocol.INPUT_OK;
    }
    private int frameReadiness(){
        long now=SystemClock.elapsedRealtime(),frame=lastUsableFrame;
        if(lastUsableEpoch!=inputEpoch()||frame<=0||frame<scopeApprovedAt||frame<ControlService.scopeChangedAt()||now-frame>=Protocol.FRAME_FRESH_MS)
            return Protocol.INPUT_STALE;
        return Protocol.INPUT_OK;
    }
    int controlReadiness(){
        int base=baseInputReadiness();if(base!=Protocol.INPUT_OK)return base;
        int scope=ControlService.scopeState(this);return scope==Protocol.INPUT_OK?frameReadiness():scope;
    }
    int textReadiness(){
        int base=baseInputReadiness();if(base!=Protocol.INPUT_OK)return base;
        if(!textAllowed||!ControlService.textScope(this))return Protocol.INPUT_TEXT_UNAVAILABLE;
        return frameReadiness();
    }
    boolean mayControl(){return controlReadiness()==Protocol.INPUT_OK;}
    boolean mayGuide(){return current==this&&!ended.get()&&streaming&&accepted&&guidance
            &&SystemClock.elapsedRealtime()<sessionExpires&&!isPaused()&&!isLocked()&&geometryValid()&&visibleNotification();}
    void end(String reason){
        if(!ended.compareAndSet(false,true))return;
        streaming=false;pending=false;accepted=false;guidance=false;control=false;textAllowed=false;paused=false;approvedApps=new String[0];controlPackage="";lastHintText="";invitation="";latest.set(null);status=reason;lastStatus=reason;
        History.save(this,"Host",reason);PairingQr.purgeAll(this);decision.countDown();
        SSLServerSocket listener=server;SSLSocket pendingSocket=handshaking,activeSocket=client;
        new Thread(()->{close(listener);close(pendingSocket);close(activeSocket);},"geo-host-close").start();
        if(Looper.myLooper()==Looper.getMainLooper())cleanup();else main.post(this::cleanup);
    }
    private void cleanup(){
        ControlService.setTextEnabled(false);main.removeCallbacksAndMessages(null);
        if(reader!=null){reader.setOnImageAvailableListener(null,null);}
        if(virtual!=null){virtual.release();virtual=null;}
        if(reader!=null){reader.close();reader=null;}
        if(captureThread!=null){captureThread.quitSafely();captureThread=null;}
        if(projection!=null){projection.unregisterCallback(projectionCallback);projection.stop();projection=null;}
        if(lockRegistered){try{unregisterReceiver(locked);}catch(Exception ignored){}lockRegistered=false;}
        if(current==this)current=null;
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    static void close(Closeable c){if(c!=null)try{c.close();}catch(IOException|RuntimeException ignored){}}
    static String safe(Exception e){return e instanceof SocketTimeoutException?"Network timed out":e instanceof SecurityException?"Permission unavailable":e.getClass().getSimpleName();}
    @Override public void onDestroy(){if(!ended.get())end("Sharing service stopped.");super.onDestroy();}
}
