package com.geo.remotecontrol;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.net.Uri;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int CAPTURE=110,NOTIFY=111,QR_IMAGE=113;
    private static final int BG=0xff0D1421,PANEL=0xff172436,TEXT=0xffF2F6FA,MUTED=0xffA9BACB,
            ACCENT=0xff68D9C4,INK=0xff102A2A,DANGER=0xffffb4aa;
    private final Handler main=new Handler(Looper.getMainLooper());
    private LinearLayout root,hostActions;
    private TextView serviceStatus,expiresText,hostHint,viewerStatus,viewerStats,viewerMode,hintStatus,hostControlStatus,viewerControlStatus,fullscreenStatus,viewerSessionTime,viewerTextStatus;
    private Button shareQrButton,approveButton,rejectButton,stopHost,hintButton,retryHost,hostAppButton,fitButton,resumeHostButton;
    private RemoteCanvas canvas;
    private ImageView qrPreview;
    private Bitmap qrBitmap;
    private String shownQr="",pendingPairing;
    private boolean manualNetwork,continueControlSetup,importingQr;
    private long importGeneration;
    private ViewerClient viewer;
    private String selectedIp;
    private boolean requestedGuidance,requestedControl,hostPage=false,viewerPage=false,resumed=false;
    private String requestedPackage="";
    private boolean requestedMulti,requestedText;
    private String[] requestedApps=new String[0];
    private long requestedDuration=SessionWindow.DEFAULT;
    private LinearLayout inputControls,viewerHeader,viewerBottom,fullscreenBar,hostControlPanel,hostSessionPanel;
    private boolean viewerFullscreen,autoFullscreen;
    private long viewerGeneration;
    private final Runnable ticker=new Runnable(){@Override public void run(){if(resumed){refresh();main.postDelayed(this,350);}}};

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        PairingQr.purgeExpired(this);
        if(ShareService.current!=null)showHost();else showHome();
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        if(ShareService.current!=null&&!hostPage&&!viewerPage)showHost();
        main.removeCallbacks(ticker);main.post(ticker);
        if(continueControlSetup){
            continueControlSetup=false;
            if(ControlService.enabled()&&!hostPage&&!viewerPage)main.post(()->{if(resumed&&!hostPage&&!viewerPage)chooseControlApp();});
            else if(!ControlService.enabled())toast("Accessibility not enabled. View-only and guided modes are still available.");
        }
        if(pendingPairing!=null&&!hostPage&&!viewerPage){
            String value=pendingPairing;pendingPairing=null;
            main.post(()->{if(resumed&&!viewerPage&&!hostPage)connect(value);});
        }
    }
    @Override protected void onPause(){
        resumed=false;main.removeCallbacks(ticker);
        // The viewer never continues monitoring in the background.
        if(viewer!=null){viewer.end("Viewer left the foreground.");}
        super.onPause();
    }
    @Override protected void onDestroy(){
        main.removeCallbacksAndMessages(null);importGeneration++;pendingPairing=null;
        if(qrPreview!=null)qrPreview.setImageDrawable(null);
        if(qrBitmap!=null){qrBitmap.recycle();qrBitmap=null;}
        if(viewer!=null)viewer.end("Viewer closed.");
        super.onDestroy();
    }
    @Override public void onBackPressed(){
        if(viewerPage){if(viewerFullscreen){autoFullscreen=false;setViewerFullscreen(false);}else leaveViewer();return;}
        if(hostPage&&ShareService.current!=null){new AlertDialog.Builder(this).setTitle("Stop sharing?")
            .setMessage("Your live session or pending invitation will end.")
            .setPositiveButton("Stop",(d,w)->{stopHost();showHome();}).setNegativeButton("Keep sharing",null).show();return;}
        if(hostPage){showHome();return;}super.onBackPressed();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable background(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void initRoot(boolean scroll){
        root=column();root.setBackgroundColor(BG);root.setPadding(dp(20),dp(14),dp(20),dp(16));
        if(Build.VERSION.SDK_INT>=30){
            root.setOnApplyWindowInsetsListener((v,i)->{
                android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                if(viewerPage&&viewerFullscreen){
                    v.setPadding(0,0,0,0);
                    android.graphics.Insets cut=i.getInsets(WindowInsets.Type.displayCutout()|WindowInsets.Type.mandatorySystemGestures());
                    if(fullscreenBar!=null&&fullscreenBar.getLayoutParams() instanceof FrameLayout.LayoutParams p){
                        p.setMargins(dp(8)+cut.left,dp(12)+cut.top,dp(8)+cut.right,0);fullscreenBar.setLayoutParams(p);
                    }
                    if(fullscreenStatus!=null&&fullscreenStatus.getLayoutParams() instanceof FrameLayout.LayoutParams p){
                        p.setMargins(dp(8)+cut.left,0,dp(8)+cut.right,dp(12)+cut.bottom);fullscreenStatus.setLayoutParams(p);
                    }
                }else v.setPadding(dp(20)+bars.left,dp(14)+bars.top,dp(20)+bars.right,dp(16)+bars.bottom);return i;
            });
        }
        if(scroll){
            ScrollView sv=new ScrollView(this);sv.setFillViewport(true);sv.setBackgroundColor(BG);sv.setClipToPadding(false);
            sv.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(sv);root.requestApplyInsets();
        }else{setContentView(root);root.requestApplyInsets();}
    }
    private TextView label(String s,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);t.setLineSpacing(dp(2),1f);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
    private void add(LinearLayout parent,View v,int marginTop){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(marginTop);parent.addView(v,p);
    }
    private TextView title(LinearLayout parent,String s){TextView v=label(s,30,TEXT,true);add(parent,v,0);return v;}
    private TextView sub(LinearLayout parent,String s){TextView v=label(s,14,MUTED,false);add(parent,v,8);return v;}
    private LinearLayout card(LinearLayout parent){
        LinearLayout c=column();c.setBackground(background(PANEL,20));c.setPadding(dp(17),dp(17),dp(17),dp(17));add(parent,c,16);return c;
    }
    private Button button(String s,boolean primary,Runnable r){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setTextColor(primary?INK:TEXT);b.setBackground(background(primary?ACCENT:0xff30465B,12));
        b.setMinHeight(dp(48));b.setPadding(dp(12),dp(10),dp(12),dp(10));
        b.setOnClickListener(v->r.run());return b;
    }
    private void enabled(Button b,boolean value){if(b==null)return;b.setEnabled(value);b.setAlpha(value?1f:0.4f);}
    private void header(String name,String subtitle){title(root,name);sub(root,subtitle);}
    private void showHome(){
        hostPage=false;viewerPage=false;canvas=null;clearQr();initRoot(true);
        header("Geo Remote Control","Secure Android-to-Android remote assistance");
        LinearLayout c=card(root);
        add(c,label("SHARE THIS PHONE",12,ACCENT,true),0);
        add(c,label("Let someone help you",22,TEXT,true),6);
        sub(c,"Share your screen, send guidance, or approve attended input inside one or several apps you choose.");
        add(c,button("Start sharing (auto network)",true,()->selectHost(false)),14);
        add(c,button("Choose network manually",false,()->selectHost(true)),8);
        LinearLayout v=card(root);
        add(v,label("CONNECT TO A PHONE",12,ACCENT,true),0);
        add(v,label("Help another device",22,TEXT,true),6);
        sub(v,"Scan the QR shown on a trusted host phone, or open a QR image sent privately by the host. No typing or pasting.");
        add(v,button("Scan pairing QR",true,this::scanQr),14);
        add(v,button("Open QR image",false,this::importQr),8);
        LinearLayout util=card(root);
        add(util,label("Privacy & history",19,TEXT,true),0);
        sub(util,"Screen sharing requires Android capture consent and local approval. Optional Accessibility enables attended gestures only inside locally selected apps. No SMS, UI tree or notification reading.");
        add(util,button("View privacy details",false,this::privacyInfo),10);
        add(util,button("Session history",false,this::history),8);
        add(util,button("Internet / VPN setup",false,this::vpnHelp),8);
        add(util,button("Connection diagnostics",false,this::connectionDiagnostics),8);
        add(util,button("Optional Accessibility settings",false,()->accessibilityDisclosure(false)),8);
        sub(root,"Wi-Fi or private mesh VPN · Pinned TLS · Attended sessions only");
        refresh();
    }
    private void privacyInfo(){
        new AlertDialog.Builder(this).setTitle("How a session uses your data")
                .setMessage("After Android capture consent and your separate approval, screen frames and battery/free storage go to the approved viewer over certificate-pinned TLS. A private VPN may transport encrypted traffic. The QR contains a temporary secret and certificate fingerprint. Camera frames are processed locally; QR images are read only when selected. Share QR only privately. In remote input mode, Accessibility uses foreground package identity locally and dispatches individual taps/swipes only inside your selected apps. Optional text input sends only viewer-entered text into ordinary focused fields after separate host authorization. No UI-tree reading, automatic commands, or unattended access. Do not use with confidential or financial apps. Stop at any time; local history is clearable.")
                .setPositiveButton("Close",null).show();
    }
    private void vpnHelp(){
        new AlertDialog.Builder(this).setTitle("Connect across different networks")
            .setMessage("LAN: connect both phones to the same private Wi-Fi. Internet: install a trusted mesh VPN such as Tailscale on both phones, authorize both in your private network, and connect the VPN. Auto network setup tries the actual active Wi-Fi/VPN IPv4. If needed choose the host VPN IPv4 manually; scan or privately share a fresh QR. The VPN is a separate app/service; Geo does not expose a public port. Ensure your VPN access policy allows the trusted viewer and permits incoming connections. Never port-forward Geo.")
            .setPositiveButton("OK",null).show();
    }
    private void connectionDiagnostics(){
        String network;
        try{
            List<String> ips=Protocol.addresses();
            String preferred=NetworkSetup.preferred(this,ips);
            network="Automatic network: "+(preferred==null?"No unambiguous active Wi-Fi/VPN address":preferred)
                    +"\nDetected private addresses: "+(ips.isEmpty()?"None":ips.toString());
        }catch(Exception e){network="Network addresses unavailable.";}
        String clock=java.text.DateFormat.getDateTimeInstance().format(new java.util.Date());
        new AlertDialog.Builder(this).setTitle("Connection diagnostics")
            .setMessage(network+"\nLocal clock: "+clock+"\nTransport: pinned TLS 1.2/1.3, automatic EC/RSA compatibility recovery.\nHost tests each selected profile before showing a QR.\n\n"+ShareService.tlsReport+"\n\nNo pairing secret is included in the TLS report.")
            .setPositiveButton("Date & time settings",(d,w)->startActivity(new Intent(Settings.ACTION_DATE_SETTINGS)))
            .setNeutralButton("Share TLS report",(d,w)->shareTlsReport())
            .setNegativeButton("Close",null).show();
    }
    private void shareTlsReport(){
        // Export only the fixed per-profile recovery report, not the network/QR fields.
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,ShareService.tlsReport);
        try{startActivity(Intent.createChooser(send,"Share redacted TLS report"));}
        catch(RuntimeException e){toast("No sharing app available.");}
    }
    private void accessibilityDisclosure(boolean continueSetup){
        new AlertDialog.Builder(this).setTitle("Optional attended Accessibility permission")
            .setMessage("If enabled by you in Android Settings, Geo can identify the foreground application's package and perform an individual tap, swipe or supported navigation action for a trusted viewer only during an explicitly approved session. The permitted apps and optional ordinary-text editing are chosen here by you, not remotely. Geo does not read UI text, passwords, notifications or run unattended commands. You can disable the service in Android Settings. If Android blocks it, respect the security decision. View-only and guided modes do not need this permission.")
            .setPositiveButton("Open Accessibility settings",(d,w)->{continueControlSetup=continueSetup;startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));})
            .setNegativeButton("Cancel",null).show();
    }
    private void history(){
        String value=History.read(this);TextView t=label(value.isEmpty()?"No sessions yet.":value,14,TEXT,false);
        t.setPadding(dp(18),dp(10),dp(18),dp(12));ScrollView sc=new ScrollView(this);sc.addView(t);
        new AlertDialog.Builder(this).setTitle("Local session history").setView(sc)
                .setNegativeButton("Clear",(d,w)->History.clear(this)).setPositiveButton("Close",null).show();
    }
    private void selectHost(boolean manual){
        manualNetwork=manual;
        if(ShareService.current!=null){showHost();return;}
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},NOTIFY);return;
        }
        if(!getSystemService(NotificationManager.class).areNotificationsEnabled()){
            new AlertDialog.Builder(this).setTitle("Enable notifications").setMessage("Sharing requires a visible ongoing stop notification.")
                    .setPositiveButton("Settings",(d,w)->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())))
                    .setNegativeButton("Cancel",null).show();return;
        }
        try{
            List<String> list=Protocol.addresses();
            String auto=manual?null:NetworkSetup.preferred(this,list);
            if(auto!=null){selectedIp=auto;chooseMode();return;}
            String[] addresses=list.toArray(new String[0]);
            String[] display=new String[addresses.length+1];
            for(int n=0;n<addresses.length;n++)display[n]=addresses[n]+(Protocol.vpnRange(addresses[n])?" · possible mesh VPN":" · private address");
            display[addresses.length]="Enter host private/VPN IPv4 manually";
            new AlertDialog.Builder(this).setTitle("Choose host address (LAN / VPN)")
                    .setItems(display,(d,w)->{if(w==addresses.length)manualHostIp();else{selectedIp=addresses[w];chooseMode();}})
                    .setNegativeButton("Cancel",null).setNeutralButton("VPN help",(d,w)->vpnHelp()).show();
        }catch(Exception e){toast("Could not find network addresses.");}
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r==NOTIFY){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)selectHost(manualNetwork);else toast("Notifications are required for safe sharing.");}
    }
    private void manualHostIp(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setHint("100.x.x.x or 192.168.x.x");
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);input.setPadding(dp(16),dp(12),dp(16),dp(12));
        new AlertDialog.Builder(this).setTitle("Host private IPv4").setView(input)
            .setMessage("Use the actual IP assigned to this phone by your private VPN or Wi-Fi. The listener must bind to it.")
            .setPositiveButton("Continue",(d,w)->{
                String ip=input.getText().toString().trim();
                if(!Protocol.allowedIp(ip)){toast("Only private IPv4 or a VPN address is allowed.");return;}
                selectedIp=ip;chooseMode();
            }).setNegativeButton("Cancel",null).show();
    }
    private void chooseMode(){
        requestedPackage="";requestedApps=new String[0];requestedControl=false;requestedGuidance=false;requestedMulti=false;requestedText=false;
        new AlertDialog.Builder(this).setTitle("Choose assistance mode")
            .setItems(new String[]{"View only — screen, battery and storage","Guided assistance — fixed suggestions",
                    "Remote control — single app","Multi-App Control — approved app group"},(d,w)->{
                requestedGuidance=w>=1;requestedControl=w>=2;requestedMulti=w==3;
                if(requestedControl){
                    if(!ControlService.enabled()){accessibilityDisclosure(true);return;}
                    chooseControlApp();
                }else chooseSessionSettings();
            }).setNegativeButton("Cancel",null).show();
    }
    private java.util.TreeMap<String,String> localApps(){
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<android.content.pm.ResolveInfo> found=getPackageManager().queryIntentActivities(launcher,0);
        java.util.TreeMap<String,String> entries=new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        java.util.HashSet<String> seen=new java.util.HashSet<>();
        for(android.content.pm.ResolveInfo info:found){
            if(info.activityInfo==null)continue;
            String pkg=info.activityInfo.packageName;
            if(!ControlService.eligible(pkg,getPackageName())||!seen.add(pkg))continue;
            entries.put(info.loadLabel(getPackageManager()).toString()+" — "+pkg,pkg);
        }
        return entries;
    }
    private void chooseControlApp(){
        if(!requestedMulti){
            chooseLocalApp("Select one app you authorize",pkg->{requestedPackage=pkg;requestedApps=new String[]{pkg};chooseSessionSettings();});return;
        }
        java.util.TreeMap<String,String> entries=localApps();
        if(entries.size()<2){toast("Fewer than two eligible apps found. Use Single App Control.");return;}
        String[] titles=entries.keySet().toArray(new String[0]);boolean[] selected=new boolean[titles.length];
        new AlertDialog.Builder(this).setTitle("Select 2–24 apps for this session")
            .setMultiChoiceItems(titles,selected,(d,index,checked)->selected[index]=checked)
            .setPositiveButton("Continue",(d,w)->{
                java.util.ArrayList<String> apps=new java.util.ArrayList<>();
                for(int n=0;n<titles.length;n++)if(selected[n])apps.add(entries.get(titles[n]));
                if(apps.size()<2||apps.size()>Protocol.MAX_APPS){toast("Select 2–24 eligible apps.");return;}
                requestedApps=apps.toArray(new String[0]);requestedPackage=requestedApps[0];chooseSessionSettings();
            }).setNegativeButton("Cancel",null).show();
    }
    private void chooseLocalApp(String title,java.util.function.Consumer<String> selected){
        java.util.TreeMap<String,String> entries=localApps();
        if(entries.isEmpty()){toast("No eligible launchable apps found.");return;}
        String[] titles=entries.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(title).setItems(titles,(d,w)->selected.accept(entries.get(titles[w])))
            .setNegativeButton("Cancel",null).show();
    }
    private void chooseSessionSettings(){
        durationDialog("Session settings",requestedDuration,requestedControl,true,ms->{requestedDuration=ms;confirmSharing();});
    }
    private void durationDialog(String title,long current,boolean canEnableText,boolean setup,java.util.function.LongConsumer save){
        LinearLayout panel=column();panel.setPadding(dp(20),dp(10),dp(20),dp(12));
        EditText amount=new EditText(this);amount.setInputType(InputType.TYPE_CLASS_NUMBER);amount.setSingleLine(true);
        int unit=current%SessionWindow.DAY==0?2:current%SessionWindow.HOUR==0?1:0;
        amount.setText(Long.toString(current/(unit==2?SessionWindow.DAY:unit==1?SessionWindow.HOUR:SessionWindow.MINUTE)));
        add(panel,amount,0);
        Spinner units=new Spinner(this);units.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Minutes","Hours","Days"}));units.setSelection(unit);add(panel,units,4);
        sub(panel,"Choose 1 minute to 7 days. The host must confirm attendance every 30 minutes. Screen lock pauses input and capture; Android may end the projection.");
        CheckBox text=new CheckBox(this);text.setText("Allow viewer text entry in ordinary focused fields (Android 13+)");text.setChecked(requestedText);
        if(canEnableText&&Build.VERSION.SDK_INT>=33){add(panel,text,8);sub(panel,"Only typed text from a trusted viewer; no password or protected editor, surrounding text reading, or submit action.");}
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(scroll)
            .setPositiveButton("Continue",null).setNegativeButton("Cancel",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                long ms=SessionWindow.duration(Integer.parseInt(amount.getText().toString().trim()),units.getSelectedItemPosition());
                if(setup)requestedText=canEnableText&&Build.VERSION.SDK_INT>=33&&text.isChecked();
                dialog.dismiss();save.accept(ms);
            }catch(RuntimeException e){amount.setError("Enter a duration from 1 minute to 7 days");}
        }));
        dialog.show();
    }
    private void confirmSharing(){
        String mode=requestedControl
            ?"Your trusted viewer can control only the owner-selected app"+(requestedMulti?" group":"")+": "+String.join(", ",requestedApps)+". "
               +(requestedMulti?"The viewer may choose another app in this group during the approved session. ":"Scope changes require local approval. ")
               +(requestedText?"You also authorize text insertion into ordinary focused text fields. ":"Text input is disabled. ")
            :requestedGuidance?"The viewer may send predefined text suggestions; only you can act on them. ":"The viewer cannot send input or suggestions. ";
        new AlertDialog.Builder(this).setTitle(requestedControl?"Authorize attended remote input?":"Start an assisted session?")
            .setMessage("Only share with someone you trust. Host address: "+selectedIp+". Android will ask for permission to capture your screen. After separate local approval, screen frames and battery/free-storage status are sent over pinned TLS. "+mode
                    +"Maximum duration: "+SessionWindow.format(requestedDuration/1000)+". Confirm attendance every 30 minutes. Screen lock pauses the session or ends it if Android stops projection. Stop from this app or its notification. Do not show confidential information.")
            .setPositiveButton("I agree, continue",(a,b)->projectionConsent()).setNegativeButton("Cancel",null).show();
    }
    private void projectionConsent(){
        MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
        Intent i=Build.VERSION.SDK_INT>=34?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();
        startActivityForResult(i,CAPTURE);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==IntentIntegrator.REQUEST_CODE){
            IntentResult scan=IntentIntegrator.parseActivityResult(request,result,data);
            if(scan!=null&&scan.getContents()!=null)queuePairing(scan.getContents());
            else toast("QR scan cancelled. You can open a QR image instead.");
            return;
        }
        if(request==QR_IMAGE){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)decodeQrImage(data.getData());
            return;
        }
        if(request!=CAPTURE)return;
        if(result!=RESULT_OK||data==null){toast("Screen sharing was not approved.");return;}
        if(selectedIp==null){toast("Select a network address again.");return;}
        Intent i=new Intent(this,ShareService.class).putExtra("permission",data).putExtra("result",result)
                .putExtra("ip",selectedIp).putExtra("guidance",requestedGuidance)
                .putExtra("control",requestedControl).putExtra("controlPackage",requestedPackage)
                .putExtra("multi",requestedMulti).putExtra("approvedApps",requestedApps).putExtra("textAllowed",requestedText).putExtra("duration",requestedDuration);
        try{startForegroundService(i);showHost();}catch(Exception e){toast("Unable to start sharing: "+ShareService.safe(e));showHome();}
    }
    private void showHost(){
        hostPage=true;viewerPage=false;clearQr();initRoot(true);
        header("Share your screen","Only approve an expected, trusted viewer.");
        LinearLayout c=card(root);
        serviceStatus=label("Preparing invitation…",20,TEXT,true);add(c,serviceStatus,0);
        expiresText=sub(c,"");
        hostHint=label("",15,ACCENT,true);add(c,hostHint,10);hostHint.setVisibility(View.GONE);
        qrPreview=new ImageView(this);qrPreview.setContentDescription("Temporary secure pairing QR");
        qrPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);qrPreview.setBackgroundColor(0xffffffff);
        LinearLayout.LayoutParams qp=new LinearLayout.LayoutParams(-1,dp(280));qp.topMargin=dp(14);c.addView(qrPreview,qp);
        qrPreview.setVisibility(View.GONE);
        shareQrButton=button("Share QR image privately",true,this::shareQr);add(c,shareQrButton,12);
        shareQrButton.setVisibility(View.GONE);
        hostActions=column();add(c,hostActions,12);
        approveButton=button("Approve connection",true,()->{
            ShareService s=ShareService.current;
            if(s!=null&&s.awaiting()){
                if(s.controlRequested())new AlertDialog.Builder(this).setTitle("Approve remote input?")
                    .setMessage("Allow this viewer to control the following app scope: "+s.approvedDescription()+". Duration: "+SessionWindow.format(s.configuredDuration()/1000)+". Text entry: "+(s.textRequested()?"allowed in ordinary focused fields":"disabled")+". Approve and open the first selected app. Stop anytime.")
                    .setPositiveButton("Approve & open app",(d,w)->{if(ShareService.current==s&&resumed){String pkg=s.controlPackage();s.approve(true);openWhenReady(s,pkg,SystemClock.elapsedRealtime()+10_000);}refresh();})
                    .setNegativeButton("Reject",(d,w)->{if(ShareService.current==s)s.approve(false);refresh();}).show();
                else s.approve(true);
            }refresh();
        });add(hostActions,approveButton,0);
        rejectButton=button("Reject connection",false,()->{ShareService s=ShareService.current;if(s!=null)s.approve(false);refresh();});add(hostActions,rejectButton,8);
        hostControlPanel=column();
        hostControlStatus=label("",13,ACCENT,true);add(hostControlPanel,hostControlStatus,0);
        hostAppButton=button("Open / change approved app",true,this::switchHostApp);add(hostControlPanel,hostAppButton,8);
        add(c,hostControlPanel,12);hostControlPanel.setVisibility(View.GONE);
        hostSessionPanel=column();
        resumeHostButton=button("Resume / confirm attendance",true,()->{
            ShareService session=ShareService.current;if(session==null||!resumed)return;
            new AlertDialog.Builder(this).setTitle("Resume the attended session?")
                    .setMessage("Allow this trusted viewer to resume sharing and the previously authorized capabilities? Keep the screen unlocked and remain present.")
                    .setPositiveButton("Resume locally",(d,w)->{if(resumed&&ShareService.current==session&&!session.resumeLocally())toast("Cannot resume. Start a fresh QR session.");refresh();})
                    .setNegativeButton("Cancel",null).show();
        });add(hostSessionPanel,resumeHostButton,4);
        add(hostSessionPanel,button("Change remaining duration",false,()->{
            ShareService session=ShareService.current;if(session==null||!session.sharing()||!resumed)return;
            durationDialog("Set remaining duration",session.configuredDuration(),false,false,ms->{
                if(resumed&&ShareService.current==session&&session.adjustDuration(ms))toast("Duration updated (maximum total 7 days).");
                else toast("Duration could not be changed.");
                refresh();
            });
        }),6);
        add(c,hostSessionPanel,10);hostSessionPanel.setVisibility(View.GONE);
        stopHost=button("STOP SHARING",false,this::stopHost);stopHost.setTextColor(DANGER);add(c,stopHost,16);
        retryHost=button("Regenerate QR / retry (new approval)",true,()->{showHome();selectHost(false);});add(c,retryHost,8);
        retryHost.setVisibility(View.GONE);
        add(c,button("TLS diagnostics",false,this::connectionDiagnostics),8);
        LinearLayout info=card(root);
        add(info,label("Before you approve",18,TEXT,true),0);
        sub(info,"Show the QR to the trusted viewer or share the image privately. The QR expires in 500 seconds (8 min 20 sec) and can be used once. Confirm that you are expecting the displayed network address. The host-selected session duration is independent of the QR. Long sessions require confirmation every 30 minutes.");
        sub(info,"Android’s screen-sharing indicator and notification remain visible. Guided suggestions are text only. In control mode, input is limited to the locally selected foreground app. Screen lock pauses capture/input or ends the session if Android stops projection. Confirm locally before resuming. Rotation, loss of Accessibility or disconnect ends the session.");
        add(root,button("Return to home",false,()->{if(ShareService.current==null)showHome();else onBackPressed();}),18);
        refresh();
    }
    private void openWhenReady(ShareService session,String pkg,long deadline){
        // Triggered only by a local approval button, never a remote packet.
        if(!resumed||ShareService.current!=session||session.isEnded()||!pkg.equals(session.controlPackage()))return;
        if(session.sharing()){openLocalApprovedApp(session,pkg);return;}
        if(SystemClock.elapsedRealtime()<deadline)main.postDelayed(()->openWhenReady(session,pkg,deadline),150);
        else toast("Open your approved app manually when sharing is live.");
    }
    private void openLocalApprovedApp(ShareService session,String pkg){
        if(!resumed||ShareService.current!=session||!session.sharing()||session.isPaused()||!session.permitsApp(pkg)
                ||!ControlService.eligible(pkg,getPackageName()))return;
        Intent launch=getPackageManager().getLaunchIntentForPackage(pkg);
        if(launch==null){toast("Open the approved app manually.");return;}
        try{startActivity(launch);}catch(RuntimeException e){toast("Open the approved app manually.");}
    }
    private void switchHostApp(){
        ShareService session=ShareService.current;
        if(session==null||!session.sharing()||!session.controlRequested()||!resumed||session.isPaused())return;
        if(session.multiRequested()){
            String[] apps=session.approvedApps();
            new AlertDialog.Builder(this).setTitle("Open an approved app").setItems(apps,(d,w)->openLocalApprovedApp(session,apps[w]))
                    .setNegativeButton("Cancel",null).show();return;
        }
        chooseLocalApp("Choose app to authorize now",pkg->new AlertDialog.Builder(this)
                .setTitle("Approve this app?")
                .setMessage("Allow the trusted viewer to control "+pkg+" only while it is in front? Previous app authorization will be replaced. Do not open sensitive apps.")
                .setPositiveButton("Approve & open",(d,w)->{
                    if(!resumed||ShareService.current!=session)return;
                    if(session.changeApprovedApp(pkg))openLocalApprovedApp(session,pkg);
                    else toast("App switch unavailable. Wait for current gesture or start a new session.");
                }).setNegativeButton("Cancel",null).show());
    }
    private void clearQr(){
        if(qrPreview!=null)qrPreview.setImageDrawable(null);
        if(qrBitmap!=null){qrBitmap.recycle();qrBitmap=null;}
        if(!shownQr.isEmpty())PairingQr.purgeAll(this);
        shownQr="";
    }
    private void renderQr(String invitation){
        if(invitation.equals(shownQr))return;
        clearQr();
        if(invitation.isEmpty()){qrPreview.setVisibility(View.GONE);shareQrButton.setVisibility(View.GONE);return;}
        try{
            qrBitmap=PairingQr.bitmap(invitation);shownQr=invitation;
            qrPreview.setImageBitmap(qrBitmap);qrPreview.setVisibility(View.VISIBLE);
            shareQrButton.setVisibility(View.VISIBLE);
        }catch(Exception e){qrPreview.setVisibility(View.GONE);shareQrButton.setVisibility(View.GONE);serviceStatus.setText("QR rendering failed. Stop and start again.");}
    }
    private void shareQr(){
        ShareService s=ShareService.current;
        if(s==null||s.invite().isEmpty()||!s.invite().equals(shownQr)||qrBitmap==null){toast("Start a fresh QR session.");return;}
        new AlertDialog.Builder(this).setTitle("Share this secret QR?")
            .setMessage("Only send this one-time QR image to your trusted viewer through a private channel. Anyone who has it can request a connection until it expires. You must still approve.")
            .setPositiveButton("Share privately",(d,w)->{
                if(ShareService.current!=s||!s.invite().equals(shownQr)||qrBitmap==null||shownQr.isEmpty()){toast("QR expired.");return;}
                try{
                    java.io.File f=PairingQr.createShare(this,qrBitmap);
                    Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".pairing",f);
                    Intent intent=new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    intent.setClipData(ClipData.newRawUri("Temporary pairing QR",uri));
                    startActivity(Intent.createChooser(intent,"Send only to trusted viewer"));
                }catch(Exception e){toast("Could not share QR image.");}
            }).setNegativeButton("Cancel",null).show();
    }
    private void scanQr(){
        if(importingQr||ShareService.current!=null||viewerPage)return;
        if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)){toast("Camera not available. Open a QR image.");return;}
        IntentIntegrator scan=new IntentIntegrator(this);
        scan.setCaptureActivity(QrScanActivity.class);
        scan.setDesiredBarcodeFormats(java.util.Collections.singletonList("QR_CODE"));
        scan.setPrompt("Scan the trusted host QR");
        scan.setBeepEnabled(false);scan.setBarcodeImageEnabled(false);scan.setOrientationLocked(true);
        try{scan.initiateScan();}catch(RuntimeException e){toast("Camera unavailable. Open QR image instead.");}
    }
    private void importQr(){
        if(importingQr||ShareService.current!=null||viewerPage)return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(intent,QR_IMAGE);}catch(RuntimeException e){toast("No image picker available.");}
    }
    private void decodeQrImage(Uri uri){
        if(importingQr||hostPage||viewerPage)return;
        importingQr=true;long generation=++importGeneration;toast("Reading QR image…");
        new Thread(()->{
            String value=null;
            try{value=PairingQr.decodeImage(getContentResolver(),uri);}catch(Exception ignored){}
            String decoded=value;
            main.post(()->{
                if(isFinishing()||isDestroyed()||generation!=importGeneration)return;
                importingQr=false;
                if(hostPage||viewerPage)return;
                if(decoded==null)toast("No valid Geo pairing QR found. Choose the original QR image.");
                else queuePairing(decoded);
            });
        },"geo-qr-image").start();
    }
    private void queuePairing(String value){
        if(hostPage||viewerPage||ShareService.current!=null)return;
        try{
            String checked=Protocol.Pairing.parse(value).encode();
            if(resumed)connect(checked);else pendingPairing=checked;
        }catch(IllegalArgumentException invalid){toast("Invalid or older QR. Scan a new GRC7 QR.");}
    }
    private void stopHost(){
        ShareService s=ShareService.current;if(s!=null)s.end("Sharing stopped locally.");refresh();
    }
    private void refresh(){
        if(hostPage){
            ShareService s=ShareService.current;
            if(s==null){
                serviceStatus.setText(ShareService.lastStatus);expiresText.setText("No active session");hostHint.setVisibility(View.GONE);
                renderQr("");qrPreview.setVisibility(View.GONE);shareQrButton.setVisibility(View.GONE);hostActions.setVisibility(View.GONE);hostControlPanel.setVisibility(View.GONE);hostSessionPanel.setVisibility(View.GONE);enabled(stopHost,false);retryHost.setVisibility(View.VISIBLE);
            }else{
                serviceStatus.setText(s.status()+(s.awaiting()?"\n"+(s.controlRequested()?"Remote input requested: "+s.controlPackage():s.guidanceRequested()?"Guided assistance requested (text only)":"View-only requested"):""));
                expiresText.setText(s.sharing()?"Session remaining: "+SessionWindow.format(s.secondsRemaining()):s.awaiting()?"Approve within "+s.secondsRemaining()+"s":s.invitationReady()?"Invitation expires in "+s.secondsRemaining()+"s":"QR timer starts after secure setup");
                String note=s.hint();hostHint.setText("Viewer suggests: "+note);hostHint.setVisibility(s.sharing()&&!note.isEmpty()?View.VISIBLE:View.GONE);
                renderQr(s.invite());
                hostActions.setVisibility(s.awaiting()?View.VISIBLE:View.GONE);enabled(stopHost,true);retryHost.setVisibility(View.GONE);
                hostControlPanel.setVisibility(s.sharing()&&s.controlRequested()?View.VISIBLE:View.GONE);
                hostSessionPanel.setVisibility(s.sharing()?View.VISIBLE:View.GONE);
                resumeHostButton.setVisibility(s.sharing()&&s.isPaused()?View.VISIBLE:View.GONE);
                enabled(resumeHostButton,s.canResume());
                if(s.sharing()&&s.controlRequested()){
                    hostAppButton.setText(s.multiRequested()?"Open an approved app":"Open / change approved app");
                    enabled(hostAppButton,!s.isPaused());
                    hostControlStatus.setText("Approved: "+s.approvedDescription()+"\n"+Protocol.inputMessage(s.controlReadiness())
                        +(s.textRequested()?"\nText: "+Protocol.inputMessage(s.textReadiness()):""));
                }
            }
        }
    }
    private void connect(String invitation){
        if(ShareService.current!=null){toast("Stop hosting before connecting to another phone.");return;}
        try{Protocol.Pairing p=Protocol.Pairing.parse(invitation);showViewer(p);}
        catch(IllegalArgumentException e){toast(e.getMessage());}
    }
    private void showViewer(Protocol.Pairing pair){
        viewerPage=true;hostPage=false;viewerFullscreen=false;autoFullscreen=false;initRoot(false);
        viewerHeader=column();add(root,viewerHeader,0);
        LinearLayout top=row();TextView t=label("Remote session",23,TEXT,true);
        top.addView(t,new LinearLayout.LayoutParams(0,-2,1));Button stop=button("Disconnect",false,this::leaveViewer);
        stop.setTextColor(DANGER);top.addView(stop,new LinearLayout.LayoutParams(-2,dp(44)));add(viewerHeader,top,0);
        viewerStatus=label("Connecting…",13,ACCENT,true);add(viewerHeader,viewerStatus,4);
        viewerMode=label("Approval required",12,MUTED,false);add(viewerHeader,viewerMode,2);
        viewerStats=label("Battery and storage • waiting",12,MUTED,false);add(viewerHeader,viewerStats,2);
        viewerSessionTime=label("Session time —",12,ACCENT,true);add(viewerHeader,viewerSessionTime,2);
        LinearLayout display=row();
        Button full=button("Fullscreen",true,()->{autoFullscreen=false;setViewerFullscreen(true);});
        fitButton=button("Fit screen",false,this::toggleFit);
        Button resetZoom=button("Reset zoom",false,()->{if(canvas!=null)canvas.resetZoom();});
        addEqual(display,full);addEqual(display,fitButton);addEqual(display,resetZoom);add(viewerHeader,display,5);
        FrameLayout stage=new FrameLayout(this);
        LinearLayout.LayoutParams cv=new LinearLayout.LayoutParams(-1,0,1);root.addView(stage,cv);
        canvas=new RemoteCanvas(this);stage.addView(canvas,new FrameLayout.LayoutParams(-1,-1));
        canvas.setFeedback(this::inputFeedback);
        fullscreenBar=row();fullscreenBar.setPadding(dp(3),dp(3),dp(3),dp(3));fullscreenBar.setBackground(background(0xe6172436,12));
        Button exit=button("Exit",false,()->{autoFullscreen=false;setViewerFullscreen(false);});
        Button tools=button("Tools",false,this::fullscreenTools);
        Button disconnect=button("Stop",false,this::leaveViewer);disconnect.setTextColor(DANGER);
        fullscreenBar.addView(exit);fullscreenBar.addView(tools);fullscreenBar.addView(disconnect);
        FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END);bar.setMargins(dp(8),dp(12),dp(8),0);
        stage.addView(fullscreenBar,bar);fullscreenBar.setVisibility(View.GONE);
        fullscreenStatus=label("Connecting…",12,TEXT,true);fullscreenStatus.setBackground(background(0xe6172436,10));fullscreenStatus.setPadding(dp(8),dp(5),dp(8),dp(5));
        FrameLayout.LayoutParams fs=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);fs.setMargins(dp(8),0,dp(8),dp(12));
        stage.addView(fullscreenStatus,fs);fullscreenStatus.setVisibility(View.GONE);
        viewerBottom=column();add(root,viewerBottom,0);
        viewerControlStatus=label("Awaiting approval",12,ACCENT,true);add(viewerBottom,viewerControlStatus,4);
        inputControls=column();LinearLayout nav=row();
        addEqual(nav,button("Remote Back",false,()->sendNavigation(1)));addEqual(nav,button("Remote Home",false,()->sendNavigation(2)));add(inputControls,nav,2);
        LinearLayout requests=row();addEqual(requests,button("Approved apps",false,this::chooseRemoteApp));
        addEqual(requests,button("Remote keyboard",false,this::remoteKeyboard));add(inputControls,requests,2);
        viewerTextStatus=label("Text input not yet authorized",12,MUTED,false);add(inputControls,viewerTextStatus,2);
        add(viewerBottom,inputControls,0);inputControls.setVisibility(View.GONE);
        hintButton=button("Send a suggestion",false,this::chooseSuggestion);add(viewerBottom,hintButton,2);enabled(hintButton,false);
        hintStatus=label("View-only until the host approves guidance.",12,MUTED,false);add(viewerBottom,hintStatus,3);
        LinearLayout qualityRow=row();TextView q=label("Stream quality",13,MUTED,true);qualityRow.addView(q,new LinearLayout.LayoutParams(0,-2,1));
        Spinner quality=new Spinner(this);
        ArrayAdapter<String> choices=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Data saver · 4 fps","Balanced · 8 fps","Detailed · 12 fps"});
        quality.setAdapter(choices);quality.setSelection(1);qualityRow.addView(quality,new LinearLayout.LayoutParams(-2,dp(42)));add(viewerBottom,qualityRow,0);
        quality.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int n,long id){if(viewer!=null)viewer.quality(n);}public void onNothingSelected(AdapterView<?> p){}});
        long generation=++viewerGeneration;
        viewer=new ViewerClient(pair,new ViewerClient.Events(){
            private boolean current(){return viewerPage&&generation==viewerGeneration;}
            public void state(String value){if(current()){viewerStatus.setText(value);fullscreenStatus.setText(value);}}
            public void accepted(int mode){
                boolean guidance=mode!=Protocol.VIEW;boolean control=mode==Protocol.CONTROL;
                if(!current())return;viewerStatus.setText("CONNECTED • encrypted");
                viewerMode.setText(control?"REMOTE INPUT • host-approved app scope":guidance?"Guided assistance • host acts manually":"View only • no remote input");
                inputControls.setVisibility(control?View.VISIBLE:View.GONE);canvas.enableInput(control);
                viewerControlStatus.setText(control?"Waiting for host to open approved app":"View only / guidance");fullscreenStatus.setText(control?"Waiting for control readiness":"Connected • view only / guidance");
                hintStatus.setText(control?"Tap, double tap, hold or swipe in the image. Pinch with two fingers to zoom locally.":guidance?"Send a predefined suggestion to the host.":"Host chose view only.");
                enabled(hintButton,guidance);
                if(viewer!=null)viewer.quality(quality.getSelectedItemPosition());
            }
            public void controlState(int state){
                if(current()){
                    int effective=viewer==null?Protocol.INPUT_PAUSED:viewer.inputReadiness();
                    String message=effective==Protocol.INPUT_OK?"Remote input ready":Protocol.inputMessage(effective);
                    viewerControlStatus.setText(message);
                    if(!fullscreenStatus.getText().toString().startsWith("Input")&&!fullscreenStatus.getText().toString().equals("Sending input…"))
                        fullscreenStatus.setText(message);
                }
            }
            public void inputResult(int result){if(current())inputFeedback(result==Protocol.INPUT_OK?"Input dispatched — check host screen":Protocol.inputMessage(result));}
            public void appList(String[] labels){if(current()&&labels.length>0)viewerMode.setText("REMOTE INPUT • "+labels.length+" authorized apps");}
            public void textState(int state){if(current())viewerTextStatus.setText("Keyboard: "+Protocol.inputMessage(state));}
            public void sessionState(boolean paused,long seconds){if(current()){
                String remaining=SessionWindow.format(seconds);
                viewerSessionTime.setText("Session remaining: "+remaining);
                if(paused){canvas.hideFrame();viewerStatus.setText("PAUSED • host confirmation required");fullscreenStatus.setText("Paused • host must resume locally • "+remaining);}
                else if(viewerStatus.getText().toString().startsWith("PAUSED")){viewerStatus.setText("CONNECTED • encrypted");fullscreenStatus.setText("Resumed • waiting for fresh screen");}
            }}
            public void hintAcknowledged(String note){if(current())inputFeedback("Host received: "+note);}
            public void frame(android.graphics.Bitmap bitmap){if(current())canvas.image(bitmap);else bitmap.recycle();}
            public void stats(String value){if(current())viewerStats.setText(value);}
            public void ended(String reason){
                History.save(MainActivity.this,"Viewer",reason);
                if(current()){
                    viewer=null;setViewerFullscreen(false);inputControls.setVisibility(View.GONE);
                    viewerStatus.setText(reason);viewerMode.setText("Session ended");viewerStats.setText("No connection");viewerSessionTime.setText("Session time —");
                    viewerControlStatus.setText("Remote input inactive");enabled(hintButton,false);hintStatus.setText("No active session.");canvas.clear();
                }
            }
        });
        canvas.attach(viewer);viewer.start();
        if(getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){autoFullscreen=true;setViewerFullscreen(true);}
    }
    private void addEqual(LinearLayout row,Button b){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(44),1);if(row.getChildCount()>0)p.leftMargin=dp(5);row.addView(b,p);
    }
    private void toggleFit(){if(canvas!=null){canvas.setFill(!canvas.isFill());if(fitButton!=null)fitButton.setText(canvas.isFill()?"Fill screen":"Fit screen");}}
    private void inputFeedback(String message){
        if(!viewerPage)return;
        if(hintStatus!=null)hintStatus.setText(message);
        if(fullscreenStatus!=null)fullscreenStatus.setText(message);
        long generation=viewerGeneration;
        main.postDelayed(()->{
            if(viewerPage&&generation==viewerGeneration&&viewer!=null&&fullscreenStatus.getText().toString().equals(message))
                fullscreenStatus.setText(Protocol.inputMessage(viewer.inputReadiness()));
        },2000);
    }
    private void sendNavigation(int nav){
        if(viewer!=null){int result=viewer.navigate(nav);inputFeedback(result==Protocol.INPUT_OK?"Sending input…":Protocol.inputMessage(result));}
    }
    private void requestHostAction(int action){
        if(viewer==null||!viewer.canGuide()){inputFeedback("Host approval required.");return;}
        viewer.suggest(action);inputFeedback("Waiting for host to receive request…");
    }
    private void chooseRemoteApp(){
        ViewerClient connection=viewer;
        if(connection==null)return;
        String[] names=connection.approvedAppNames();
        if(names.length==0){requestHostAction(6);return;}
        new AlertDialog.Builder(this).setTitle("Open host-authorized app").setItems(names,(d,w)->{
            if(viewer!=connection||!resumed)return;
            int result=connection.launchApp(w);inputFeedback(result==Protocol.INPUT_OK?"Requesting approved app…":Protocol.inputMessage(result));
        }).setNegativeButton("Cancel",null).show();
    }
    private void remoteKeyboard(){
        ViewerClient connection=viewer;
        if(connection==null)return;
        int ready=connection.textReadiness();
        if(ready!=Protocol.INPUT_OK){inputFeedback(Protocol.inputMessage(ready));return;}
        int epoch=connection.currentEpoch();
        LinearLayout panel=column();panel.setPadding(dp(16),dp(10),dp(16),dp(8));
        sub(panel,"Type text to insert into the currently focused ordinary field. No password fields or automatic submission.");
        EditText value=new EditText(this);value.setHint("Type here");value.setMinLines(2);
        value.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        value.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);value.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        value.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(Protocol.MAX_TEXT_BYTES)});
        add(panel,value,4);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Remote keyboard").setView(panel)
                .setPositiveButton("Send text",(d,w)->{
                    if(viewer!=connection||!resumed)return;
                    int result=connection.typeText(value.getText().toString(),epoch);value.setText("");
                    inputFeedback(result==Protocol.INPUT_OK?"Sending text…":Protocol.inputMessage(result));
                }).setNeutralButton("Backspace",(d,w)->{
                    if(viewer==connection&&resumed)textDelete(connection,false,epoch);
                }).setNegativeButton("Close",null).create();
        add(panel,button("Delete forward",false,()->{
            if(viewer==connection&&resumed)textDelete(connection,true,epoch);dialog.dismiss();
        }),8);
        dialog.setOnDismissListener(d->value.setText(""));dialog.show();
    }
    private void textDelete(ViewerClient connection,boolean forward,int epoch){
        int result=connection.deleteText(forward,epoch);inputFeedback(result==Protocol.INPUT_OK?"Sending edit…":Protocol.inputMessage(result));
    }
    private void fullscreenTools(){
        String[] choices={"Toggle fit / fill","Reset local zoom","Remote Back","Remote Home","Approved apps","Remote keyboard","Ask host: Recent Apps"};
        new AlertDialog.Builder(this).setTitle("Session controls").setItems(choices,(d,w)->{
            switch(w){case 0:toggleFit();break;case 1:if(canvas!=null)canvas.resetZoom();break;case 2:sendNavigation(1);break;case 3:sendNavigation(2);break;case 4:chooseRemoteApp();break;case 5:remoteKeyboard();break;case 6:requestHostAction(7);break;}
        }).setNegativeButton("Close",null).show();
    }
    private void setViewerFullscreen(boolean value){
        if(!viewerPage||viewerHeader==null)return;
        viewerFullscreen=value;canvas.cancelTouches();
        viewerHeader.setVisibility(value?View.GONE:View.VISIBLE);viewerBottom.setVisibility(value?View.GONE:View.VISIBLE);
        fullscreenBar.setVisibility(value?View.VISIBLE:View.GONE);fullscreenStatus.setVisibility(value?View.VISIBLE:View.GONE);
        View decor=getWindow().getDecorView();
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController controller=getWindow().getInsetsController();
            if(controller!=null){
                if(value){controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);controller.hide(WindowInsets.Type.systemBars());}
                else controller.show(WindowInsets.Type.systemBars());
            }
        }else{
            decor.setSystemUiVisibility(value?(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE):0);
        }
        root.setPadding(value?0:dp(20),value?0:dp(14),value?0:dp(20),value?0:dp(16));
        root.requestApplyInsets();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(!viewerPage||viewer==null)return;
        boolean landscape=config.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        if(landscape&&!viewerFullscreen){autoFullscreen=true;setViewerFullscreen(true);}
        else if(!landscape&&autoFullscreen){autoFullscreen=false;setViewerFullscreen(false);}
    }
    private void chooseSuggestion(){
        if(viewer==null||!viewer.canGuide())return;
        String[] choices=new String[7];for(int i=0;i<choices.length;i++)choices[i]=Protocol.hintMessage(i+1);
        new AlertDialog.Builder(this).setTitle("Suggest an action (does not control the phone)").setItems(choices,(d,w)->{
            if(viewer==null||!viewer.canGuide())return;
            int id=w+1;long generation=viewerGeneration;
            hintStatus.setText("Awaiting host confirmation…");
            enabled(hintButton,false);viewer.suggest(id);
            main.postDelayed(()->{if(viewerPage&&generation==viewerGeneration&&viewer!=null&&viewer.canGuide())enabled(hintButton,true);},3000);
            main.postDelayed(()->{if(viewerPage&&generation==viewerGeneration&&hintStatus.getText().toString().equals("Awaiting host confirmation…"))hintStatus.setText("No receipt confirmed. You may try again.");},5000);
        }).setNegativeButton("Cancel",null).show();
    }
    private void leaveViewer(){setViewerFullscreen(false);if(viewer!=null){viewer.end("Disconnected locally.");viewer=null;}viewerGeneration++;if(canvas!=null)canvas.clear();showHome();}
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
}
