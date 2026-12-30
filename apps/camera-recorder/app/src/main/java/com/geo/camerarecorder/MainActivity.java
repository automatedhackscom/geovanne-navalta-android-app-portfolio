package com.geo.camerarecorder;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.*;
import android.media.projection.MediaProjectionManager;
import android.util.DisplayMetrics;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int BG=0xff101827, PANEL=0xff1b293d, WHITE=0xfff1f5f9, MUTED=0xffaabbd0, MINT=0xff53e0c1;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private TextureView preview; private ImageView livePreview; private Button startScreen; private boolean consentPending,screenMode; private TextView state, info, previewLabel; private Spinner lens, quality;
    private Switch auto, audio; private EditText seconds, zoom, minutes; private Button start, stop, showPreview, openVideo;
    private CameraDevice previewCamera; private CameraCaptureSession previewSession; private Surface previewSurface;
    private int previewGeneration; private boolean active, previewWanted, launchPending;
    private SharedPreferences prefs;private Button proButton,galleryButton;private TextView health;private SeekBar liveZoom;private Button resumeZoom,photo;private long lastHealthUi;
    @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("settings",MODE_PRIVATE);buildUi();}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));return d;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void add(LinearLayout root,View v,int h,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,h<0?h:dp(h));p.topMargin=dp(margin);root.addView(v,p);}
    private Button button(String s,int color){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(color==MINT?BG:WHITE);b.setBackground(rounded(color));return b;}
    private void label(LinearLayout r,String s){add(r,text(s,13,MUTED,true),-2,12);}
    private Spinner spinner(String... options){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,options);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);return s;}
    private EditText number(String val,boolean decimal){EditText e=new EditText(this);e.setTextColor(WHITE);e.setTextSize(17);e.setSingleLine(true);e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|(decimal?android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL:0));e.setText(val);e.setSelectAllOnFocus(true);return e;}
    private void buildUi(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);LinearLayout r=column();r.setPadding(dp(20),dp(18),dp(20),dp(24));scroll.addView(r);setContentView(scroll);
        add(r,text("GEO CAMERA TOOLS  /  V1.2",12,MINT,true),-2,0);add(r,text("Camera Recorder",30,WHITE,true),-2,6);
        add(r,text("Record locally, with optional automatic zoom and a visible recording notification. Start while this app is open, then lock your screen if needed.",15,MUTED,false),-2,8);
        LinearLayout card=column();card.setPadding(dp(14),dp(14),dp(14),dp(14));card.setBackground(rounded(PANEL));add(r,card,-2,16);
        state=text("Ready",20,WHITE,true);info=text("00:00 · 1.00×",17,MINT,true);add(card,state,-2,0);add(card,info,-2,6);
        preview=new TextureView(this);preview.setOpaque(true);preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){if(previewWanted)beginPreview();}
            public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture t){if(livePreview==null||livePreview.getVisibility()!=View.VISIBLE)closePreview();return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture t){}
        });preview.setVisibility(View.GONE);add(r,preview,220,12);
        livePreview=new ImageView(this);livePreview.setScaleType(ImageView.ScaleType.FIT_CENTER);livePreview.setBackgroundColor(0xff080c12);livePreview.setVisibility(View.GONE);add(r,livePreview,260,12);
        livePreview.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_UP&&RecorderService.status.recording){RecorderService.focus(Math.max(0,Math.min(1,e.getX()/Math.max(1,v.getWidth()))),Math.max(0,Math.min(1,e.getY()/Math.max(1,v.getHeight()))));return true;}return true;});
        liveZoom=new SeekBar(this);liveZoom.setMax(90);liveZoom.setVisibility(View.GONE);liveZoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){if(user&&RecorderService.status.recording)RecorderService.setManualZoom(1+n/10f);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});add(r,liveZoom,45,4);resumeZoom=button("Resume configured auto zoom",PANEL);resumeZoom.setVisibility(View.GONE);resumeZoom.setOnClickListener(v->RecorderService.resumeAutoZoom());add(r,resumeZoom,44,4);photo=button("Take photo from live camera",PANEL);photo.setVisibility(View.GONE);photo.setOnClickListener(v->RecorderService.snapshot(this));add(r,photo,44,4);
        previewLabel=text("Show or hide the camera preview before or during recording. Live view uses the existing recording session.",13,MUTED,false);add(r,previewLabel,-2,8);
        showPreview=button("Show camera preview",PANEL);add(r,showPreview,48,8);showPreview.setOnClickListener(v->{
            if(previewWanted){hidePreview();return;}
            if(!granted(Manifest.permission.CAMERA)){requestPermissions(new String[]{Manifest.permission.CAMERA},12);return;}
            previewWanted=true;showPreview.setText("Hide camera preview");
            if(RecorderService.status.recording){RecorderService.previewRequested=true;livePreview.setVisibility(View.VISIBLE);previewLabel.setText("Waiting for live camera frame…");}
            else{preview.setVisibility(View.VISIBLE);if(preview.isAvailable())beginPreview();}
        });
        label(r,"CAMERA");lens=spinner("Rear camera","Front camera");lens.setSelection(prefs.getInt("lens",0));add(r,lens,48,0);
        lens.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int pos,long id){if(previewWanted&&!RecorderService.status.busy&&!ScreenRecorderService.status.busy){closePreview();previewWanted=true;beginPreview();}}});
        label(r,"VIDEO RESOLUTION (best supported up to)");quality=spinner("HD · up to 720p","Full HD · up to 1080p");quality.setSelection(prefs.getInt("quality",0));add(r,quality,48,0);
        audio=new Switch(this);audio.setText("Record microphone audio (optional)");audio.setTextColor(WHITE);audio.setChecked(prefs.getBoolean("audio",false));add(r,audio,48,8);
        auto=new Switch(this);auto.setText("Automatic zoom in / out");auto.setTextColor(WHITE);auto.setChecked(prefs.getBoolean("auto",true));add(r,auto,48,2);
        label(r,"SECONDS PER ZOOM DIRECTION (2–120)");seconds=number(prefs.getString("seconds","10"),false);add(r,seconds,48,0);
        label(r,"MAXIMUM ZOOM (1.0–10.0×, limited by camera)");zoom=number(prefs.getString("zoom","2.0"),true);add(r,zoom,48,0);
        label(r,"AUTO-STOP AFTER MINUTES (1–120)");minutes=number(prefs.getString("minutes","30"),false);add(r,minutes,48,0);
        add(r,text("Video is recorded only after you press Start. The system camera indicator and recording notification remain active. Only record people or places where you have permission.",13,MUTED,false),-2,12);
        start=button("Start camera recording",MINT);add(r,start,54,14);start.setOnClickListener(v->startRecording());
        startScreen=button("Start screen recording",0xff26517a);add(r,startScreen,54,8);startScreen.setOnClickListener(v->requestScreenRecording());
        add(r,text("Screen recording uses Android's sharing confirmation. Resolution, microphone and auto-stop settings apply. Camera zoom does not apply to screen capture.",13,MUTED,false),-2,8);
        stop=button("Stop & save MP4",0xffa33248);add(r,stop,54,8);stop.setOnClickListener(v->{try{startService(ScreenRecorderService.status.busy?new Intent(this,ScreenRecorderService.class).setAction(ScreenRecorderService.STOP):new Intent(this,RecorderService.class).setAction(RecorderService.STOP));}catch(Exception e){message(e.getMessage());}});
        openVideo=button("Open last saved video",PANEL);add(r,openVideo,48,8);openVideo.setOnClickListener(v->{android.net.Uri uri=RecorderService.lastSaved;if(uri!=null){try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){message("Open your Gallery or Movies folder.");}}});
        proButton=button("Pro recording settings",PANEL);add(r,proButton,48,8);proButton.setOnClickListener(v->startActivity(new Intent(this,ProActivity.class)));
        galleryButton=button("Video gallery & editor",PANEL);add(r,galleryButton,48,8);galleryButton.setOnClickListener(v->startActivity(new Intent(this,GalleryActivity.class)));
        health=text("",13,MUTED,false);add(r,health,-2,10);
        add(r,text("Output: Movies/GeoCameraRecorder • MP4 • H.264 / H.265 if supported • AAC audio if enabled • No network upload",12,MUTED,false),-2,12);
    }
    private void message(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private boolean granted(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    private void startRecording(){
        if(launchPending||consentPending||RecorderService.status.busy||ScreenRecorderService.status.busy||!active)return;
        if(new ProSettings(this).toolbar&&!android.provider.Settings.canDrawOverlays(this)){message("Grant overlay permission in Pro settings first.");return;}
        int sec, mins;float max;
        try{sec=Integer.parseInt(seconds.getText().toString());mins=Integer.parseInt(minutes.getText().toString());max=Float.parseFloat(zoom.getText().toString());if(sec<2||sec>120||mins<1||mins>120||!Float.isFinite(max)||max<1||max>10)throw new IllegalArgumentException();}catch(Exception e){message("Use 2–120 seconds, 1–10× zoom and 1–120 minutes.");return;}
        ArrayList<String> required=new ArrayList<>();if(!granted(Manifest.permission.CAMERA))required.add(Manifest.permission.CAMERA);if(audio.isChecked()&&!granted(Manifest.permission.RECORD_AUDIO))required.add(Manifest.permission.RECORD_AUDIO);if(Build.VERSION.SDK_INT<=28&&!granted(Manifest.permission.WRITE_EXTERNAL_STORAGE))required.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);if(Build.VERSION.SDK_INT>=33&&!granted(Manifest.permission.POST_NOTIFICATIONS))required.add(Manifest.permission.POST_NOTIFICATIONS);
        if(!required.isEmpty()){requestPermissions(required.toArray(new String[0]),11);return;}
        NotificationManager nm=getSystemService(NotificationManager.class);if(!nm.areNotificationsEnabled()){message("Enable app notifications in Android Settings before recording.");return;}if(Build.VERSION.SDK_INT>=26){NotificationChannel c=nm.getNotificationChannel("recording_v1");if(c!=null&&c.getImportance()==NotificationManager.IMPORTANCE_NONE){message("Enable the Active camera recording notification channel.");return;}}
        prefs.edit().putInt("lens",lens.getSelectedItemPosition()).putInt("quality",quality.getSelectedItemPosition()).putBoolean("audio",audio.isChecked()).putBoolean("auto",auto.isChecked()).putString("seconds",seconds.getText().toString()).putString("zoom",zoom.getText().toString()).putString("minutes",minutes.getText().toString()).apply();
        Intent i=new Intent(this,RecorderService.class).setAction(RecorderService.START).putExtra("front",lens.getSelectedItemPosition()==1).putExtra("hd",quality.getSelectedItemPosition()==1).putExtra("audio",audio.isChecked()).putExtra("auto",auto.isChecked()).putExtra("interval",sec).putExtra("minutes",mins).putExtra("zoom",max).putExtra("rotation",getWindowManager().getDefaultDisplay().getRotation()*90);
        boolean hadPreview=previewWanted;hidePreview();screenMode=false;launchPending=true;refresh();
        ui.postDelayed(()->{if(!active){launchPending=false;refresh();return;}try{if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}catch(Exception e){message("Unable to start: "+e.getMessage());}ui.postDelayed(()->{launchPending=false;refresh();},1000);},hadPreview?450:0);
    }
    @Override public void onRequestPermissionsResult(int request,String[] p,int[] results){super.onRequestPermissionsResult(request,p,results);boolean ok=results.length>0;for(int x:results)ok&=x==PackageManager.PERMISSION_GRANTED;message(ok?"Permission granted. Tap the button again.":"Required permission denied. Check Android app permissions.");}
    private void beginPreview(){
        if(!active||!previewWanted||!preview.isAvailable()||RecorderService.status.busy||ScreenRecorderService.status.busy||launchPending||consentPending||previewCamera!=null)return;
        final int generation=++previewGeneration;
        try{CameraManager cm=getSystemService(CameraManager.class);String id=CameraUtil.select(cm,lens.getSelectedItemPosition()==1);android.util.Size[] sizes=cm.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(SurfaceTexture.class);SurfaceTexture t=preview.getSurfaceTexture();if(t==null)return;android.util.Size best=sizes[0];for(android.util.Size s:sizes)if(s.getWidth()==1280&&s.getHeight()==720)best=s;t.setDefaultBufferSize(best.getWidth(),best.getHeight());
            cm.openCamera(id,new CameraDevice.StateCallback(){public void onOpened(CameraDevice d){if(generation!=previewGeneration||!previewWanted||!active){d.close();return;}previewCamera=d;try{previewSurface=new Surface(t);CaptureRequest.Builder req=d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);req.addTarget(previewSurface);d.createCaptureSession(Collections.singletonList(previewSurface),new CameraCaptureSession.StateCallback(){public void onConfigured(CameraCaptureSession s){if(generation!=previewGeneration){s.close();return;}previewSession=s;try{s.setRepeatingRequest(req.build(),null,ui);}catch(Exception e){previewError(generation,e.getMessage());}}public void onConfigureFailed(CameraCaptureSession s){s.close();previewError(generation,"Preview setup failed");}},ui);}catch(Exception e){previewError(generation,e.getMessage());}}public void onDisconnected(CameraDevice d){d.close();previewError(generation,"Camera disconnected");}public void onError(CameraDevice d,int e){d.close();previewError(generation,"Camera error "+e);}},ui);
        }catch(Exception e){previewError(generation,e.getMessage());}
    }
    private void previewError(int gen,String msg){if(gen==previewGeneration){closePreview();preview.setVisibility(View.GONE);showPreview.setText("Show camera preview");message("Preview: "+msg);}}
    private void closePreview(){previewWanted=false;previewGeneration++;if(previewSession!=null){previewSession.close();previewSession=null;}if(previewCamera!=null){previewCamera.close();previewCamera=null;}if(previewSurface!=null){previewSurface.release();previewSurface=null;}}
    private void hidePreview(){
        closePreview();RecorderService.previewRequested=false;RecorderService.previewFrame=null;
        preview.setVisibility(View.GONE);livePreview.setImageDrawable(null);livePreview.setVisibility(View.GONE);showPreview.setText("Show camera preview");
    }
    private void requestScreenRecording(){
        if(!active||launchPending||consentPending||RecorderService.status.busy||ScreenRecorderService.status.busy)return;
        int mins;try{mins=Integer.parseInt(minutes.getText().toString());if(mins<1||mins>120)throw new IllegalArgumentException();}catch(Exception e){message("Use 1–120 minutes.");return;}
        ArrayList<String> required=new ArrayList<>();
        ProSettings pro=new ProSettings(this);if(pro.screenAudio>=3&&Build.VERSION.SDK_INT<29){message("Internal audio requires Android 10+");return;}
        if((pro.facecam||pro.toolbar)&&!android.provider.Settings.canDrawOverlays(this)){message("Grant overlay permission in Pro settings first.");return;}
        if(pro.facecam&&!granted(Manifest.permission.CAMERA))required.add(Manifest.permission.CAMERA);
        if((pro.screenAudio>=2||(pro.screenAudio==0&&audio.isChecked()))&&!granted(Manifest.permission.RECORD_AUDIO))required.add(Manifest.permission.RECORD_AUDIO);
        if(Build.VERSION.SDK_INT<=28&&!granted(Manifest.permission.WRITE_EXTERNAL_STORAGE))required.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        if(Build.VERSION.SDK_INT>=33&&!granted(Manifest.permission.POST_NOTIFICATIONS))required.add(Manifest.permission.POST_NOTIFICATIONS);
        if(!required.isEmpty()){requestPermissions(required.toArray(new String[0]),13);return;}
        NotificationManager nm=getSystemService(NotificationManager.class);if(!nm.areNotificationsEnabled()){message("Enable app notifications before recording.");return;}
        if(Build.VERSION.SDK_INT>=26){NotificationChannel c=nm.getNotificationChannel(ScreenRecorderService.CHANNEL);if(c!=null&&c.getImportance()==NotificationManager.IMPORTANCE_NONE){message("Enable screen recording notifications.");return;}}
        hidePreview();consentPending=true;refresh();
        try{startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),41);}catch(Exception e){consentPending=false;refresh();message("Screen capture unavailable: "+e.getMessage());}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);if(req!=41)return;consentPending=false;
        if(result!=RESULT_OK||data==null){message("Screen recording cancelled.");refresh();return;}
        if(RecorderService.status.busy||ScreenRecorderService.status.busy){message("Stop the current recording first.");refresh();return;}
        try{
            int mins=Integer.parseInt(minutes.getText().toString());if(mins<1||mins>120)throw new IllegalArgumentException("Use 1–120 minutes");
            DisplayMetrics dm=new DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(dm);
            Intent i=new Intent(this,ScreenRecorderService.class).setAction(ScreenRecorderService.START).putExtra("result",result).putExtra("consent",data).putExtra("width",dm.widthPixels).putExtra("height",dm.heightPixels).putExtra("density",dm.densityDpi).putExtra("front",lens.getSelectedItemPosition()==1).putExtra("minutes",mins).putExtra("audio",audio.isChecked()).putExtra("hd",quality.getSelectedItemPosition()==1);
            prefs.edit().putString("minutes",minutes.getText().toString()).putBoolean("audio",audio.isChecked()).putInt("quality",quality.getSelectedItemPosition()).apply();
            screenMode=true;launchPending=true;refresh();if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
            ui.postDelayed(()->{launchPending=false;refresh();},1000);
        }catch(Exception e){launchPending=false;refresh();message("Screen recording: "+e.getMessage());}
    }
    private void refresh(){
        RecorderService.Status camera=RecorderService.status,screen=ScreenRecorderService.status;
        boolean busy=camera.busy||screen.busy||launchPending||consentPending;
        if(camera.busy)screenMode=false;else if(screen.busy)screenMode=true;
        RecorderService.Status s=screenMode?screen:camera;
        state.setText(consentPending?"Waiting for screen sharing permission…":launchPending&&!s.busy?"Starting…":s.message);
        long t=s.recording?Math.max(0,(SystemClock.elapsedRealtime()-s.started)/1000):0;
        info.setText(screenMode?String.format(Locale.US,"%02d:%02d · Screen",t/60,t%60):String.format(Locale.US,"%02d:%02d · %.2f×",t/60,t%60,s.zoom));
        proButton.setEnabled(!busy);galleryButton.setEnabled(!busy);if(SystemClock.elapsedRealtime()-lastHealthUi>=1000){lastHealthUi=SystemClock.elapsedRealtime();ProSettings p=new ProSettings(this);health.setText(Health.text(this)+(s.recording?String.format(Locale.US,"\nEstimated recorded data: %.1f MB",(p.bitrate(p.edge(quality.getSelectedItemPosition()==1),screenMode)+(audio.isChecked()?p.audioRate*1000:0))*t/8e6):""));}resumeZoom.setVisibility(camera.recording?View.VISIBLE:View.GONE);photo.setVisibility(camera.recording&&RecorderService.previewSupported?View.VISIBLE:View.GONE);liveZoom.setVisibility(camera.recording?View.VISIBLE:View.GONE);if(camera.recording&&!liveZoom.isPressed())liveZoom.setProgress(Math.max(0,Math.min(90,Math.round((camera.zoom-1)*10))));
        start.setEnabled(!busy);startScreen.setEnabled(!busy);stop.setEnabled(camera.busy||screen.busy);
        showPreview.setEnabled(!busy||(camera.recording&&RecorderService.previewSupported));
        if(livePreview.getVisibility()==View.VISIBLE){
            if(!camera.recording||!RecorderService.previewSupported||!previewWanted)hidePreview();
            else{android.graphics.Bitmap b=RecorderService.previewFrame;if(b!=null){livePreview.setImageBitmap(b);previewLabel.setText("Live preview · recording continues when hidden.");}}
        }
        if(screen.busy)previewLabel.setText("For screen recording, enable the optional visible facecam in Pro settings before starting.");
        else if(camera.recording&&!RecorderService.previewSupported)previewLabel.setText("This camera does not support the additional preview stream at this resolution. Recording continues; try HD next time.");
        else if(!previewWanted)previewLabel.setText("Show or hide camera preview before or during recording.");
        lens.setEnabled(!busy);quality.setEnabled(!busy);audio.setEnabled(!busy);auto.setEnabled(!busy);seconds.setEnabled(!busy);zoom.setEnabled(!busy);minutes.setEnabled(!busy);openVideo.setEnabled(!busy&&RecorderService.lastSaved!=null);
    }
    private final Runnable poll=new Runnable(){public void run(){if(active){refresh();ui.postDelayed(this,250);}}};
    @Override protected void onResume(){super.onResume();active=true;ui.removeCallbacks(poll);ui.post(poll);}
    @Override protected void onPause(){active=false;ui.removeCallbacks(poll);hidePreview();super.onPause();}
}
