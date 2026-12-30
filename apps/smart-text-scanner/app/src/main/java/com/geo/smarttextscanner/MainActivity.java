package com.geo.smarttextscanner;

import android.Manifest;
import android.content.*;
import android.content.ClipboardManager;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.camera.core.*;
import androidx.camera.core.Camera;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.transform.CoordinateTransform;
import androidx.camera.view.transform.ImageProxyTransformFactory;
import androidx.camera.view.transform.OutputTransform;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.geo.smarttextscanner.databinding.ActivityMainBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.common.model.DownloadConditions;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** v1.1.0: retains the original CameraX stable-frame, manual capture, atomic save and TXT path. */
public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding ui;
    private final ExecutorService analysis=Executors.newSingleThreadExecutor(), disk=Executors.newSingleThreadExecutor(), images=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable saver=this::save;
    private final AtomicBoolean busy=new AtomicBoolean();
    private final Map<Integer,TextRecognizer> recognizers=new HashMap<>();
    private final EditorHistory edits=new EditorHistory();
    private final ArrayDeque<String> diagnostics=new ArrayDeque<>();
    private final ArrayDeque<Uri> importQueue=new ArrayDeque<>();
    private final List<String> rawHistory=new ArrayList<>();
    private static final int MAX_TEXT=1000000, MAX_BATCH=100;
    private SharedPreferences prefs,config;
    private SessionStore store;
    private Camera camera;private ProcessCameraProvider provider;
    private String fileName,previous="",accepted="",before="",lastSaved="";
    private volatile int stable, epoch, cameraRequest, script, interval=500, stableNeeded=3, minConfidence=0;
    private volatile long lastFrame,lastAccept,processingMs;
    private volatile boolean paused,force,loaded,active,importing,dead,opening,adaptive=true,battery=true,documentMode,correction;
    private boolean torch,front,scrollMode,autoClean,autoParagraph,showBoxes=true,backup=true,roiDraw,changing;
    private float startX,startY;
    private int exportType,importTotal,importDone,importFailed;
    private String exportText,exportName;
    private TextToSpeech tts;
    private boolean ttsReady;
    private Translator translator;
    private long translationRequest;
    private Bitmap pendingImage;
    private android.app.Dialog cornerDialog;

    private final ActivityResultLauncher<String> permission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->{
        if(ok)startCamera();else status("Camera permission denied. Import images or enable permission in Settings.");
    });
    private final ActivityResultLauncher<String[]> importer=registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(),uris->{
        if(uris!=null&&!uris.isEmpty())beginImport(uris);
    });
    private final ActivityResultLauncher<Intent> exporter=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{
        if(result.getResultCode()!=RESULT_OK||result.getData()==null||result.getData().getData()==null)return;
        Uri uri=result.getData().getData();String s=exportText,n=exportName;int type=exportType;
        if(s==null){status("Export expired; please choose Export again.");return;}
        disk.execute(()->{try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
            AndroidExport.write(out,type,n,s,store);main.post(()->status("Exported "+AndroidExport.TYPES[type]));
        }catch(Exception e){report("Export failed",e);}});
    });

    @Override protected void onCreate(Bundle state){
        config=getSharedPreferences("scanner_settings",MODE_PRIVATE);
        AppCompatDelegate.setDefaultNightMode(config.getInt("theme",AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
        super.onCreate(state);
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        ui=ActivityMainBinding.inflate(getLayoutInflater());setContentView(ui.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(ui.getRoot(),(v,insets)->{
            androidx.core.graphics.Insets sys=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
            androidx.core.graphics.Insets ime=insets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(dp(12)+sys.left,sys.top,dp(12)+sys.right,Math.max(sys.bottom,ime.bottom)+dp(6));return insets;
        });
        ViewCompat.requestApplyInsets(ui.getRoot());
        prefs=getSharedPreferences("session",MODE_PRIVATE);store=new SessionStore(this);loadSettings();
        fileName=prefs.getString("file",null);if(!SessionStore.valid(fileName))newName();
        try{String s=store.load(fileName);ui.text.setText(s);lastSaved=s;loaded=true;}
        catch(FileNotFoundException e){loaded=true;}
        catch(IOException e){status("Could not read last session. Open History or New.");log("Session read failed");}
        ui.text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_TEXT)});
        if(ui.text.length()>MAX_TEXT){paused=true;status("Large legacy session: export before editing.");}
        if(state!=null){exportType=state.getInt("exportType");exportName=state.getString("exportName");exportText=state.getString("exportText");paused=state.getBoolean("paused");}
        rebuildRaw();updateHeader();updateCount();
        ui.text.setOnTouchListener((v,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN&&!paused&&!importing){
                paused=true;force=false;epoch++;resetStability();ui.pause.setText("Resume");status("Paused for editing");
            }
            return false;
        });
        ui.text.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){if(!changing)before=s.toString();}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                if(!changing){edits.record(before,s.toString());rebuildRaw();resetStability();epoch++;}
                updateCount();main.removeCallbacks(saver);main.postDelayed(saver,800);
            }
        });
        ui.pause.setText(paused?"Resume":"Pause");
        ui.pause.setOnClickListener(v->{paused=!paused;force=false;epoch++;resetStability();ui.pause.setText(paused?"Resume":"Pause");if(paused)ui.overlay.update(Collections.emptyList(),null);status(paused?"Paused • manual capture remains available":"Scanning");});
        ui.capture.setOnClickListener(v->{if(!loaded||importing||opening)return;if(!hasCameraPermission()){permission.launch(Manifest.permission.CAMERA);return;}if(camera==null){startCamera();}force=true;status("Manual capture: hold steady");});
        ui.torch.setOnClickListener(v->{if(camera==null||!camera.getCameraInfo().hasFlashUnit()){status("No flash on this camera");return;}torch=!torch;camera.getCameraControl().enableTorch(torch);ui.torch.setText(torch?"Light on":"Light");});
        ui.fresh.setOnClickListener(v->fresh());ui.export.setOnClickListener(v->exportMenu());ui.share.setOnClickListener(v->share());
        ui.settings.setOnClickListener(v->settings());ui.history.setOnClickListener(v->history());
        ui.tools.setOnClickListener(v->editor());ui.undo.setOnClickListener(v->applyUndo(false));ui.redo.setOnClickListener(v->applyUndo(true));
        ui.importImages.setOnClickListener(v->{if(importing){cancelImport();return;}importer.launch(new String[]{"image/*"});});
        ui.area.setOnClickListener(v->{if(ui.overlay.selection()!=null||roiDraw){roiDraw=false;ui.overlay.setSelection(null);ui.area.setText("Area");status("Full frame");}else{roiDraw=true;status("Drag a rectangle over the text");ui.area.setText("Clear area");}epoch++;resetStability();});
        ui.cameraSwitch.setOnClickListener(v->{if(importing)return;front=!front;config.edit().putBoolean("front",front).apply();ui.overlay.setSelection(null);roiDraw=false;ui.area.setText("Area");startCamera();});
        ui.exposure.setOnClickListener(v->exposure());
        setupGestures();
        if(hasCameraPermission())ui.preview.post(this::startCamera);else permission.launch(Manifest.permission.CAMERA);
        tts=new TextToSpeech(this,i->{ttsReady=i==TextToSpeech.SUCCESS;});
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private boolean hasCameraPermission(){return ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;}
    private void status(String s){if(!dead&&ui!=null){ui.status.setText(s);log(s);}}
    private void log(String s){synchronized(diagnostics){if(diagnostics.size()>=150)diagnostics.removeFirst();diagnostics.addLast(new SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date())+" "+s);}android.util.Log.i("GeoScanner",s);}
    private void report(String s,Throwable e){log(s+" ["+e.getClass().getSimpleName()+"]");main.post(()->status(s+". Please retry."));}
    private void loadSettings(){
        script=config.getInt("script",0);interval=config.getInt("interval",500);stableNeeded=config.getInt("stable",3);minConfidence=config.getInt("confidence",0);
        adaptive=config.getBoolean("adaptive",true);battery=config.getBoolean("battery",true);documentMode=config.getBoolean("document",false);correction=config.getBoolean("correction",false);
        scrollMode=config.getBoolean("scroll",false);autoClean=config.getBoolean("clean",false);autoParagraph=config.getBoolean("paragraph",false);showBoxes=config.getBoolean("boxes",true);backup=config.getBoolean("backup",true);front=config.getBoolean("front",false);
    }
    private void resetStability(){previous="";accepted="";stable=0;lastAccept=0;}
    private void rebuildRaw(){rawHistory.clear();String s=ui.text.getText().toString().trim();if(!s.isEmpty())rawHistory.addAll(ScanLogic.lines(s));}
    private void updateCount(){String s=ui.text.getText().toString();ui.count.setText(ScanLogic.words(s)+" words · "+ScanLogic.characters(s)+" chars");}
    private void updateHeader(){String f=store.folder(fileName);ui.session.setText((f.isEmpty()?"Unfiled":f)+"  /  "+fileName.replace(".txt",""));}
    private void newName(){fileName="GeoScan_"+new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS",Locale.US).format(new Date())+"_"+UUID.randomUUID().toString().substring(0,8)+".txt";prefs.edit().putString("file",fileName).apply();lastSaved=null;}
    private void save(){
        if(!loaded||dead||opening)return;
        String name=fileName,s=ui.text.getText().toString();boolean b=backup;
        if(s.equals(lastSaved))return;
        lastSaved=s;
        disk.execute(()->{try{store.save(name,s,b);}catch(IOException e){report("Save failed: check storage",e);main.post(()->{if(name.equals(fileName))lastSaved=null;});}});
    }
    private void fresh(){
        if(importing||opening){status("Wait for the current operation.");return;}
        main.removeCallbacks(saver);save();epoch++;force=false;newName();loaded=true;edits.clear();rawHistory.clear();resetStability();
        changing=true;ui.text.setText("");changing=false;updateHeader();save();status("New session");
    }
    private void replaceText(String s,boolean record){
        String old=ui.text.getText().toString();if(s.length()>MAX_TEXT){status("Text exceeds editor limit");return;}
        if(record)edits.record(old,s);
        changing=true;ui.text.setText(s);ui.text.setSelection(ui.text.length());changing=false;epoch++;resetStability();rebuildRaw();
    }
    private void applyUndo(boolean redo){String now=ui.text.getText().toString();replaceText(redo?edits.redo(now):edits.undo(now),false);}
    private boolean append(String s){
        if(s.isEmpty())return false;
        Editable e=ui.text.getText();String old=e.toString();
        String addition=(e.length()>0&&e.charAt(e.length()-1)!='\n'?"\n":"")+s+"\n";
        if(e.length()+addition.length()>MAX_TEXT){paused=true;ui.pause.setText("Resume");status("Editor limit reached. Export and create a new session.");return false;}
        changing=true;e.append(addition);changing=false;edits.record(old,e.toString());return true;
    }

    private synchronized TextRecognizer recognizer(int which){
        TextRecognizer current=recognizers.get(which);if(current!=null)return current;
        switch(which){
            case 1:current=TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());break;
            case 2:current=TextRecognition.getClient(new JapaneseTextRecognizerOptions.Builder().build());break;
            case 3:current=TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());break;
            case 4:current=TextRecognition.getClient(new DevanagariTextRecognizerOptions.Builder().build());break;
            default:current=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        }
        recognizers.put(which,current);return current;
    }
    private void startCamera(){
        if(dead||!hasCameraPermission())return;
        int request=++cameraRequest;epoch++;force=false;resetStability();ui.overlay.update(Collections.emptyList(),null);torch=false;camera=null;ui.torch.setText("Light");
        ListenableFuture<ProcessCameraProvider> future=ProcessCameraProvider.getInstance(this);
        future.addListener(()->{
            if(dead||request!=cameraRequest)return;
            try{
                provider=future.get();CameraSelector selector=front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;
                if(!provider.hasCamera(selector)){front=!front;config.edit().putBoolean("front",front).apply();selector=front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;}
                Preview preview=new Preview.Builder().build();preview.setSurfaceProvider(ui.preview.getSurfaceProvider());
                ImageAnalysis.Builder builder=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST);
                if(ui.preview.getDisplay()!=null)builder.setTargetRotation(ui.preview.getDisplay().getRotation());
                ImageAnalysis frames=builder.build();frames.setAnalyzer(analysis,this::analyze);
                provider.unbindAll();
                ViewPort viewPort=ui.preview.getViewPort();
                if(viewPort!=null)camera=provider.bindToLifecycle(this,selector,new UseCaseGroup.Builder().addUseCase(preview).addUseCase(frames).setViewPort(viewPort).build());
                else camera=provider.bindToLifecycle(this,selector,preview,frames);
                status(paused?"Paused":"Point at text • "+(front?"front":"rear")+" camera");
            }catch(Exception e){report("Camera unavailable (try Flip or import)",e);}
        },ContextCompat.getMainExecutor(this));
    }
    private boolean powerSave(){PowerManager p=(PowerManager)getSystemService(POWER_SERVICE);return battery&&p!=null&&p.isPowerSaveMode();}
    @OptIn(markerClass=ExperimentalGetImage.class)
    private void analyze(ImageProxy proxy){
        long now=SystemClock.elapsedRealtime();boolean manual=force;
        if(dead||!active||!loaded||opening||importing||(paused&&!manual)||proxy.getImage()==null||
                (!manual&&now-lastFrame<ScanLogic.interval(interval,processingMs,stable,adaptive,powerSave()))||!busy.compareAndSet(false,true)){
            proxy.close();return;
        }
        lastFrame=now;int token=epoch;int rotation=proxy.getImageInfo().getRotationDegrees();
        Bitmap source=null,ocrBitmap=null;float[] page=null;Matrix inverse=new Matrix();
        try{
            ImageProxyTransformFactory factory=new ImageProxyTransformFactory();factory.setUsingRotationDegrees(true);factory.setUsingCropRect(false);
            OutputTransform from=factory.getOutputTransform(proxy);
            InputImage input;
            if(documentMode||correction){
                source=DocumentGeometry.rotate(proxy.toBitmap(),rotation,false,false);page=DocumentGeometry.detect(source);
                DocumentGeometry.Warped warped=correction&&page!=null?DocumentGeometry.warp(source,page):new DocumentGeometry.Warped(source,new Matrix());
                ocrBitmap=warped.bitmap;inverse=warped.sourceFromResult;input=InputImage.fromBitmap(ocrBitmap,0);
            }else input=InputImage.fromMediaImage(proxy.getImage(),rotation);
            final Bitmap src=source,ocr=ocrBitmap;final float[] quad=page;final Matrix back=inverse;
            recognizer(script).process(input).addOnSuccessListener(result->{
                if(!dead&&active&&!importing&&token==epoch)handle(result,from,quad,back,manual);
            }).addOnFailureListener(e->{if(token==epoch&&!dead)report("Recognition failed; next frame will retry",e);})
              .addOnCompleteListener(t->{if(ocr!=null&&ocr!=src)ocr.recycle();if(src!=null)src.recycle();proxy.close();processingMs=SystemClock.elapsedRealtime()-now;busy.set(false);closeRecognizersIfIdle();});
        }catch(RuntimeException|OutOfMemoryError e){
            if(ocrBitmap!=null&&ocrBitmap!=source)ocrBitmap.recycle();if(source!=null)source.recycle();proxy.close();busy.set(false);report("Frame processing failed",e);main.post(this::closeRecognizersIfIdle);
        }
    }
    private boolean usableConfidence(Float c){return c==null||!Float.isFinite(c)||c<=0||minConfidence==0||c*100>=minConfidence;}
    private void handle(Text result,OutputTransform from,float[] page,Matrix inverse,boolean manual){
        boolean forced=manual&&force;List<String> lines=new ArrayList<>();List<RectF> boxes=new ArrayList<>();
        CoordinateTransform transform=null;
        try{OutputTransform to=ui.preview.getOutputTransform();if(to!=null)transform=new CoordinateTransform(from,to);}catch(RuntimeException e){log("Preview transform temporarily unavailable");}
        RectF roi=ui.overlay.selection();
        if(roi!=null&&transform==null){status("Area alignment is not ready. Hold steady.");return;}
        for(Text.TextBlock block:result.getTextBlocks()){
            for(Text.Line line:block.getLines()){
                if(!usableConfidence(line.getConfidence()))continue;
                Rect rect=line.getBoundingBox();RectF mapped=null;
                if(rect!=null&&transform!=null){try{mapped=new RectF(rect);inverse.mapRect(mapped);transform.mapRect(mapped);}catch(RuntimeException ex){mapped=null;}}
                if(roi!=null&&(mapped==null||!roi.contains(mapped.centerX(),mapped.centerY())))continue;
                if(mapped!=null&&showBoxes)boxes.add(mapped);
                String s=autoClean?ScanLogic.normalize(line.getText()):line.getText();if(!s.trim().isEmpty())lines.add(s);
            }
        }
        float[] q=page==null?null:page.clone();if(q!=null&&transform!=null){try{transform.mapPoints(q);}catch(RuntimeException e){q=null;}}else q=null;
        ui.overlay.update(boxes,q);
        String frame=ScanLogic.join("\n",lines).trim();
        if(!loaded||frame.isEmpty()||(paused&&!forced))return;
        stable=TextMerger.similarity(frame,previous)>=.9?Math.min(100,stable+1):1;previous=frame;long now=SystemClock.elapsedRealtime();
        if(!forced&&(stable<stableNeeded||now-lastAccept<1000||TextMerger.similarity(frame,accepted)>=.9))return;
        List<String> add=forced?lines:(scrollMode?ScanLogic.scrollMerge(rawHistory,lines):TextMerger.newLines(rawHistory,lines));
        force=false;accepted=frame;lastAccept=now;
        if(add.isEmpty()){status("Duplicate skipped");return;}
        if(!append(autoParagraph?ScanLogic.paragraph(add):ScanLogic.join("\n",add)))return;
        rawHistory.addAll(add);
        status("Captured "+add.size()+" line(s)"+(forced?" • manual":""));
    }
    private void setupGestures(){
        ScaleGestureDetector scale=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){if(camera!=null&&!roiDraw){androidx.camera.core.ZoomState z=camera.getCameraInfo().getZoomState().getValue();if(z!=null)camera.getCameraControl().setZoomRatio(Math.max(z.getMinZoomRatio(),Math.min(z.getMaxZoomRatio(),z.getZoomRatio()*d.getScaleFactor())));}return true;}
        });
        GestureDetector tap=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(android.view.MotionEvent e){return true;}
            @Override public boolean onSingleTapUp(android.view.MotionEvent e){if(camera!=null){MeteringPoint p=ui.preview.getMeteringPointFactory().createPoint(e.getX(),e.getY());ListenableFuture<FocusMeteringResult> f=camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(p).setAutoCancelDuration(3,TimeUnit.SECONDS).build());
                f.addListener(()->{try{status(f.get().isFocusSuccessful()?"Focus locked":"Focus metering completed");}catch(Exception ex){status("Focus unavailable; try again");}},ContextCompat.getMainExecutor(MainActivity.this));}return true;}
        });
        ui.preview.setOnTouchListener((v,e)->{
            if(roiDraw){
                float x=Math.max(0,Math.min(ui.preview.getWidth(),e.getX())),y=Math.max(0,Math.min(ui.preview.getHeight(),e.getY()));
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN){startX=x;startY=y;epoch++;}
                if(e.getActionMasked()==MotionEvent.ACTION_MOVE||e.getActionMasked()==MotionEvent.ACTION_UP)ui.overlay.setSelection(new RectF(Math.min(startX,x),Math.min(startY,y),Math.max(startX,x),Math.max(startY,y)));
                if(e.getActionMasked()==MotionEvent.ACTION_UP){roiDraw=false;RectF r=ui.overlay.selection();if(r==null||r.width()<dp(25)||r.height()<dp(25)){ui.overlay.setSelection(null);ui.area.setText("Area");status("Area too small");}else status("Selected area active");epoch++;resetStability();}
                return true;
            }
            scale.onTouchEvent(e);if(!scale.isInProgress()&&e.getPointerCount()==1)tap.onTouchEvent(e);return true;
        });
    }
    private void exposure(){
        if(camera==null){status("Camera not ready");return;}
        ExposureState e=camera.getCameraInfo().getExposureState();
        if(!e.isExposureCompensationSupported()){status("Exposure adjustment unsupported by this camera");return;}
        int low=e.getExposureCompensationRange().getLower(),high=e.getExposureCompensationRange().getUpper();
        SeekBar bar=new SeekBar(this);bar.setMax(high-low);bar.setProgress(e.getExposureCompensationIndex()-low);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){if(user&&camera!=null)camera.getCameraControl().setExposureCompensationIndex(n+low);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        dialog("Exposure compensation").setView(bar).setPositiveButton("Done",null).show();
    }
    private int importGeneration,importScript;
    private void beginImport(List<Uri> uris){
        if(!loaded||opening||importing)return;
        importing=true;epoch++;force=false;resetStability();importGeneration++;importScript=script;
        importQueue.clear();for(Uri uri:uris){if(importQueue.size()>=MAX_BATCH)break;importQueue.add(uri);}
        importTotal=importQueue.size();importDone=importFailed=0;ui.importImages.setText("Cancel import");status("Importing "+importTotal+" image(s)"+(uris.size()>MAX_BATCH?" (first 100)":""));
        nextImport(importGeneration);
    }
    private void cancelImport(){
        importGeneration++;importQueue.clear();importing=false;
        if(cornerDialog!=null)cornerDialog.dismiss();
        ui.importImages.setText("Import images");status("Import cancelled; completed pages retained");
    }
    private void nextImport(int generation){
        if(dead||!importing||generation!=importGeneration)return;
        if(!active){main.postDelayed(()->nextImport(generation),500);return;}
        if(importQueue.isEmpty()){
            importing=false;ui.importImages.setText("Import images");status("Import complete • "+importDone+" processed, "+importFailed+" failed");save();return;
        }
        if(!busy.compareAndSet(false,true)){main.postDelayed(()->nextImport(generation),100);return;}
        Uri uri=importQueue.removeFirst();boolean detect=documentMode||correction;
        images.execute(()->{
            Bitmap b=null;try{
                b=DocumentGeometry.load(getContentResolver(),uri);float[] corners=detect?DocumentGeometry.detect(b):null;Bitmap bitmap=b;
                main.post(()->{
                    if(dead||!importing||generation!=importGeneration){bitmap.recycle();releaseImport(generation);return;}
                    if(importTotal==1&&correction)chooseCorners(bitmap,corners,generation);
                    else processImported(bitmap,correction?corners:null,generation);
                });
            }catch(Exception|OutOfMemoryError e){if(b!=null)b.recycle();main.post(()->{if(generation==importGeneration){importFailed++;report("Image could not be opened",e);}releaseImport(generation);});}
        });
    }
    private void chooseCorners(Bitmap b,float[] q,int generation){
        pendingImage=b;
        CornerView view=new CornerView(this,b,q);
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1,dp(320)));
        android.app.Dialog d=dialog("Adjust document corners").setMessage("Drag the four corners. Use Original to skip correction.")
                .setView(view).setPositiveButton("Correct",(x,y)->{
                    float[] adjusted=view.corners();
                    if(!DocumentGeometry.valid(adjusted,b.getWidth(),b.getHeight())){status("Invalid corner shape; using original image");adjusted=null;}
                    pendingImage=null;processImported(b,adjusted,generation);
                }).setNeutralButton("Original",(x,y)->{pendingImage=null;processImported(b,null,generation);})
                .setNegativeButton("Cancel",null).create();
        cornerDialog=d;d.setOnDismissListener(x->{cornerDialog=null;if(pendingImage==b){pendingImage=null;b.recycle();if(generation==importGeneration)importFailed++;releaseImport(generation);}});
        d.show();view.requestLayout();
    }
    private void processImported(Bitmap bitmap,float[] corners,int generation){
        if(dead||!importing||generation!=importGeneration){bitmap.recycle();releaseImport(generation);return;}
        status("Recognizing image "+(importDone+importFailed+1)+" / "+importTotal);
        images.execute(()->{
            Bitmap warped=null;
            try{
                warped=DocumentGeometry.warp(bitmap,corners).bitmap;
                Bitmap input=warped;
                if(dead){if(input!=bitmap)input.recycle();bitmap.recycle();main.post(()->releaseImport(generation));return;}
                recognizer(importScript).process(InputImage.fromBitmap(input,0)).addOnSuccessListener(r->{
                    if(dead||!importing||generation!=importGeneration)return;
                    List<String> lines=new ArrayList<>();
                    for(Text.TextBlock block:r.getTextBlocks())for(Text.Line line:block.getLines())if(usableConfidence(line.getConfidence())){String s=autoClean?ScanLogic.normalize(line.getText()):line.getText();if(!s.trim().isEmpty())lines.add(s);}
                    // Imported pages are intentional captures; repeated content is preserved.
                    if(lines.isEmpty()){importFailed++;status("No readable text in image");}
                    else if(append(autoParagraph?ScanLogic.paragraph(lines):ScanLogic.join("\n",lines))){rawHistory.addAll(lines);importDone++;}else importFailed++;
                }).addOnFailureListener(e->{if(generation==importGeneration){importFailed++;report("Image OCR failed",e);}})
                  .addOnCompleteListener(t->{if(input!=bitmap)input.recycle();bitmap.recycle();releaseImport(generation);});
            }catch(Exception|OutOfMemoryError e){if(warped!=null&&warped!=bitmap)warped.recycle();bitmap.recycle();main.post(()->{if(generation==importGeneration){importFailed++;report("Image processing failed",e);}releaseImport(generation);});}
        });
    }
    private void releaseImport(int generation){busy.set(false);closeRecognizersIfIdle();if(!dead&&importing&&generation==importGeneration)nextImport(generation);}
    private synchronized void closeRecognizersIfIdle(){
        if(busy.get())return;
        Iterator<Map.Entry<Integer,TextRecognizer>> i=recognizers.entrySet().iterator();
        while(i.hasNext()){Map.Entry<Integer,TextRecognizer> entry=i.next();if(dead||entry.getKey()!=script){entry.getValue().close();i.remove();}}
    }

    private MaterialAlertDialogBuilder dialog(String title){return new MaterialAlertDialogBuilder(this).setTitle(title);}
    private LinearLayout form(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(20),dp(8),dp(20),dp(8));return l;}
    private ScrollView scroll(LinearLayout l){ScrollView v=new ScrollView(this);v.addView(l);return v;}
    private EditText field(LinearLayout l,String hint,String value){EditText e=new EditText(this);e.setHint(hint);e.setText(value);e.setSingleLine(true);l.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;}
    private CheckBox check(LinearLayout l,String label,boolean value){CheckBox b=new CheckBox(this);b.setText(label);b.setChecked(value);l.addView(b);return b;}
    private Spinner choose(LinearLayout l,String label,String[] values,int selected){
        TextView t=new TextView(this);t.setText(label);t.setPadding(0,dp(8),0,0);l.addView(t);
        Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(Math.max(0,Math.min(values.length-1,selected)));l.addView(s,new LinearLayout.LayoutParams(-1,dp(48)));return s;
    }
    private int number(EditText e,int min,int max,int fallback){try{return Math.max(min,Math.min(max,Integer.parseInt(e.getText().toString().trim())));}catch(NumberFormatException ex){return fallback;}}
    private void settings(){
        LinearLayout l=form();
        Spinner language=choose(l,"OCR script (bundled, offline)",new String[]{"Latin (English, Filipino, European languages)","Chinese","Japanese","Korean","Devanagari (Hindi, etc.)"},script);
        int themeValue=config.getInt("theme",-1);Spinner theme=choose(l,"Appearance",new String[]{"System","Light","Dark"},themeValue==AppCompatDelegate.MODE_NIGHT_YES?2:themeValue==AppCompatDelegate.MODE_NIGHT_NO?1:0);
        EditText intervalField=field(l,"Scan interval ms (150–3000)",String.valueOf(interval));intervalField.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        EditText stabilityField=field(l,"Stable frames (1–6)",String.valueOf(stableNeeded));stabilityField.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        EditText confidenceField=field(l,"Confidence threshold % (0–100; unknown allowed)",String.valueOf(minConfidence));confidenceField.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        CheckBox a=check(l,"Adaptive scan rate",adaptive),b=check(l,"Battery saver when system power saving is active",battery);
        CheckBox c=check(l,"Live OCR bounding boxes",showBoxes),d=check(l,"Continuous scroll capture (suffix overlap only)",scrollMode);
        CheckBox e=check(l,"Automatic punctuation spacing cleanup",autoClean),f=check(l,"Paragraph reconstruction on capture",autoParagraph);
        CheckBox g=check(l,"Detect bright document boundary",documentMode),h=check(l,"Perspective correction (auto live, adjustable import)",correction);
        CheckBox i=check(l,"Local automatic backup snapshots",backup),j=check(l,"Download translation models on Wi-Fi only",config.getBoolean("wifi",true));
        dialog("Scanner settings").setView(scroll(l)).setNegativeButton("Cancel",null).setPositiveButton("Apply",(dlg,w)->{
            if(importing){status("Cancel or finish import before changing settings");return;}
            int mode=theme.getSelectedItemPosition()==2?AppCompatDelegate.MODE_NIGHT_YES:theme.getSelectedItemPosition()==1?AppCompatDelegate.MODE_NIGHT_NO:AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            config.edit().putInt("script",language.getSelectedItemPosition()).putInt("theme",mode)
                .putInt("interval",number(intervalField,150,3000,500)).putInt("stable",number(stabilityField,1,6,3)).putInt("confidence",number(confidenceField,0,100,0))
                .putBoolean("adaptive",a.isChecked()).putBoolean("battery",b.isChecked()).putBoolean("boxes",c.isChecked()).putBoolean("scroll",d.isChecked())
                .putBoolean("clean",e.isChecked()).putBoolean("paragraph",f.isChecked()).putBoolean("document",g.isChecked()).putBoolean("correction",h.isChecked())
                .putBoolean("backup",i.isChecked()).putBoolean("wifi",j.isChecked()).apply();
            loadSettings();epoch++;force=false;resetStability();closeRecognizersIfIdle();ui.overlay.update(Collections.emptyList(),null);save();status("Settings applied");
            disk.execute(()->main.post(()->{if(!dead)AppCompatDelegate.setDefaultNightMode(mode);}));
        }).show();
    }
    private void editor(){
        String[] options={"Find / Replace","Copy selection or all","Paste from clipboard","Clean punctuation spacing","Reconstruct paragraphs","Read aloud","Stop reading","Translate (on-device)","Move session to folder","Restore latest local backup","Diagnostics"};
        dialog("Editor tools").setItems(options,(d,which)->{
            switch(which){
                case 0:findReplace();break;
                case 1:copy(selectedText());break;
                case 2:paste();break;
                case 3:replaceText(ScanLogic.clean(ui.text.getText().toString()),true);break;
                case 4:replaceText(ScanLogic.paragraph(ScanLogic.lines(ui.text.getText().toString())),true);break;
                case 5:speak();break;
                case 6:if(tts!=null)tts.stop();break;
                case 7:translation();break;
                case 8:moveFolder();break;
                case 9:restoreBackup();break;
                case 10:diagnostics();break;
            }
        }).show();
    }
    private String selectedText(){int a=ui.text.getSelectionStart(),b=ui.text.getSelectionEnd();return a>=0&&b>=0&&a!=b?ui.text.getText().subSequence(Math.min(a,b),Math.max(a,b)).toString():ui.text.getText().toString();}
    private void copy(String text){ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(ClipData.newPlainText("Geo Scanner",text));status("Copied to clipboard");}
    private void paste(){
        ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(!clipboard.hasPrimaryClip())return;
        ClipData data=clipboard.getPrimaryClip();if(data==null||data.getItemCount()==0)return;
        String s=data.getItemAt(0).coerceToText(this).toString(),old=ui.text.getText().toString();
        int a=ui.text.getSelectionStart(),b=ui.text.getSelectionEnd();if(a<0||b<0)a=b=old.length();
        int start=Math.min(a,b),end=Math.max(a,b);replaceText(old.substring(0,start)+s+old.substring(end),true);
    }
    private void findReplace(){
        LinearLayout l=form();EditText needle=field(l,"Find text",""),replacement=field(l,"Replace with","");
        dialog("Find and replace").setView(l).setNegativeButton("Cancel",null).setNeutralButton("Find next",(d,w)->{
            String n=needle.getText().toString(),s=ui.text.getText().toString();if(n.isEmpty())return;
            int pos=s.indexOf(n,Math.max(0,ui.text.getSelectionEnd()));if(pos<0)pos=s.indexOf(n);if(pos<0){status("Text not found");return;}
            paused=true;epoch++;force=false;ui.pause.setText("Resume");ui.text.requestFocus();ui.text.setSelection(pos,pos+n.length());status("Match found");
        }).setPositiveButton("Replace all",(d,w)->{String n=needle.getText().toString();if(!n.isEmpty())replaceText(ScanLogic.replace(ui.text.getText().toString(),n,replacement.getText().toString()),true);}).show();
    }
    private void speak(){
        if(!ttsReady||tts==null){status("Text-to-speech engine not ready");return;}
        Locale locale=script==1?Locale.CHINESE:script==2?Locale.JAPANESE:script==3?Locale.KOREAN:script==4?new Locale("hi","IN"):Locale.getDefault();
        if(tts.setLanguage(locale)<TextToSpeech.LANG_AVAILABLE){status("TTS voice not installed for selected language");return;}
        String s=selectedText();if(s.trim().isEmpty())return;
        if(s.length()>30000){status("Select up to 30,000 characters to read aloud.");return;}
        tts.stop();int max=Math.min(3000,TextToSpeech.getMaxSpeechInputLength());
        for(int offset=0;offset<s.length();){int end=Math.min(s.length(),offset+max);if(end<s.length()&&Character.isHighSurrogate(s.charAt(end-1)))end--;int split=s.lastIndexOf(' ',end-1);if(end<s.length()&&split>offset+max/2)end=split+1;
            if(tts.speak(s.substring(offset,end),offset==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,null,"geo"+offset)==TextToSpeech.ERROR){status("TTS queue failed");return;}offset=end;}
        status("Reading text aloud");
    }
    private void translation(){
        String input=selectedText();if(input.trim().isEmpty())return;
        if(input.length()>15000){status("Select at most 15,000 characters to translate at once");return;}
        String[] codes={"en","tl","es","fr","de","ja","ko","zh","hi","id","vi","ar","ru","pt","it","th"};
        String[] names={"English","Filipino","Spanish","French","German","Japanese","Korean","Chinese","Hindi","Indonesian","Vietnamese","Arabic","Russian","Portuguese","Italian","Thai"};
        LinearLayout l=form();Spinner from=choose(l,"Source language",names,config.getInt("translate_from",0)),to=choose(l,"Target language",names,config.getInt("translate_to",1));
        dialog("On-device translation").setMessage("First use may download language models. After that, translation runs on-device without uploading your text.").setView(l).setNegativeButton("Cancel",null)
          .setPositiveButton("Translate",(d,w)->{
            int a=from.getSelectedItemPosition(),b=to.getSelectedItemPosition();config.edit().putInt("translate_from",a).putInt("translate_to",b).apply();
            if(a==b){translationResult(input);return;}
            String src=TranslateLanguage.fromLanguageTag(codes[a]),dst=TranslateLanguage.fromLanguageTag(codes[b]);
            if(src==null||dst==null){status("Language is not supported by this translation engine");return;}
            if(translator!=null)translator.close();long request=++translationRequest;
            Translator client=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(dst).build());translator=client;
            DownloadConditions.Builder conditions=new DownloadConditions.Builder();if(config.getBoolean("wifi",true))conditions.requireWifi();
            status("Preparing translation models…");
            client.downloadModelIfNeeded(conditions.build()).addOnSuccessListener(v->{
                if(dead||translationRequest!=request)return;
                status("Translating on-device…");client.translate(input).addOnSuccessListener(result->{if(!dead&&translationRequest==request){translationResult(result);client.close();translator=null;}})
                    .addOnFailureListener(e->{if(translationRequest==request){report("Translation failed",e);client.close();translator=null;}});
            }).addOnFailureListener(e->{if(translationRequest==request){report("Model unavailable; check network or Wi-Fi setting",e);client.close();translator=null;}});
          }).show();
    }
    private void translationResult(String s){dialog("Translation").setMessage(s).setNegativeButton("Close",null).setNeutralButton("Copy",(d,w)->copy(s)).setPositiveButton("Append",(d,w)->{append(s);rebuildRaw();}).show();}
    private void diagnostics(){
        String text; synchronized(diagnostics){text=ScanLogic.join("\n",diagnostics);}
        text="Geo Scanner 1.1.0\nAPI "+Build.VERSION.SDK_INT+" · "+(front?"front":"rear")+" camera\nOCR duration: "+processingMs+" ms\nEffective scan interval: "+ScanLogic.interval(interval,processingMs,stable,adaptive,powerSave())+" ms\n\n"+text;
        String output=text;dialog("Diagnostics (session only)").setMessage(output).setNeutralButton("Copy",(d,w)->copy(output)).setPositiveButton("Close",null).show();
    }
    private void exportMenu(){
        if(!loaded||opening)return;
        dialog("Export format").setItems(AndroidExport.TYPES,(d,type)->{
            save();exportType=type;exportText=ui.text.getText().toString();exportName=fileName;
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(AndroidExport.MIME[type])
                .putExtra(Intent.EXTRA_TITLE,type==5?"GeoScanner_Backup.zip":fileName.substring(0,fileName.length()-4)+"."+AndroidExport.EXT[type]);
            try{exporter.launch(i);}catch(ActivityNotFoundException e){report("No document picker",e);}
        }).show();
    }
    private void share(){
        String text=ui.text.getText().toString();if(text.length()>150000){status("Large document; use Export rather than Share");return;}
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),"Share text"));
    }
    private void moveFolder(){
        if(!loaded||opening||importing)return;
        LinearLayout l=form();EditText folder=field(l,"Folder name (blank = Unfiled)",store.folder(fileName));String name=fileName;
        dialog("Organize session").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Move",(d,w)->{
            String value=folder.getText().toString();
            disk.execute(()->{try{store.folder(name,value);main.post(()->{if(!dead&&name.equals(fileName)){updateHeader();status("Folder updated");}});}catch(IOException e){report("Folder update failed",e);}});
        }).show();
    }
    private void restoreBackup(){
        if(importing||opening)return;
        String name=fileName;
        disk.execute(()->{try{String text=store.backup(name);main.post(()->{if(!dead&&name.equals(fileName))dialog("Restore automatic backup?").setMessage("The editor will be replaced with the last stored snapshot. Undo is available.").setNegativeButton("Cancel",null).setPositiveButton("Restore",(d,w)->{if(name.equals(fileName))replaceText(text,true);}).show();});}
            catch(IOException e){report("No backup available for this session",e);}});
    }
    private static final class HistoryRow {
        final String name,folder,preview;
        HistoryRow(String n,String f,String c){name=n;folder=f;preview=c.replaceAll("\\s+"," ").trim();}
        String label(){return (folder.isEmpty()?"Unfiled":folder)+" / "+name.replace(".txt","")+"\n"+preview;}
    }
    private void history(){
        if(opening||importing){status("Wait for the current operation");return;}
        save();
        LinearLayout l=form();EditText query=field(l,"Search name, folder or scanned text","");
        TextView resultCount=new TextView(this);l.addView(resultCount);
        ListView list=new ListView(this);l.addView(list,new LinearLayout.LayoutParams(-1,dp(340)));
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1);list.setAdapter(adapter);
        List<HistoryRow> visible=new ArrayList<>();
        androidx.appcompat.app.AlertDialog sheet=dialog("Scan history").setView(l).setPositiveButton("Close",null).create();
        java.util.concurrent.atomic.AtomicInteger generation=new java.util.concurrent.atomic.AtomicInteger();
        Runnable search=()->{
            final int token=generation.incrementAndGet();String q=query.getText().toString().toLowerCase(Locale.ROOT);
            resultCount.setText("Searching…");
            disk.execute(()->{
                List<HistoryRow> rows=new ArrayList<>();
                for(String name:store.list()){
                    if(generation.get()!=token||dead)return;
                    try{String f=store.folder(name),text=store.load(name);
                        if(name.toLowerCase(Locale.ROOT).contains(q)||f.toLowerCase(Locale.ROOT).contains(q)||text.toLowerCase(Locale.ROOT).contains(q)){
                            String preview=text.substring(0,Math.min(160,text.length()));
                            rows.add(new HistoryRow(name,f,preview));
                        }
                    }catch(IOException e){log("History entry unavailable");}
                }
                main.post(()->{if(dead||!sheet.isShowing()||generation.get()!=token)return;
                    visible.clear();visible.addAll(rows);adapter.clear();for(HistoryRow row:rows)adapter.add(row.label());
                    resultCount.setText(rows.size()+" matching session(s)");adapter.notifyDataSetChanged();
                });
            });
        };
        query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){generation.incrementAndGet();main.removeCallbacks(search);main.postDelayed(search,300);}public void afterTextChanged(Editable e){}});
        sheet.setOnDismissListener(x->{generation.incrementAndGet();main.removeCallbacks(search);});
        list.setOnItemClickListener((p,v,pos,id)->{
            if(pos>=visible.size())return;HistoryRow row=visible.get(pos);sheet.dismiss();
            dialog(row.name).setItems(new String[]{"Open session","Delete session and local backup"},(d,which)->{
                if(which==0)openSession(row.name);else dialog("Permanently delete session?").setMessage(row.name).setNegativeButton("Cancel",null).setPositiveButton("Delete",(x,y)->deleteSession(row.name)).show();
            }).show();
        });sheet.show();search.run();
    }
    private void openSession(String name){
        if(name.equals(fileName)){status("Session already open");return;}
        if(importing||opening)return;
        main.removeCallbacks(saver);save();opening=true;epoch++;force=false;
        disk.execute(()->{try{String text=store.load(name);main.post(()->{
            if(dead)return;if(text.length()>MAX_TEXT){opening=false;status("Session exceeds editor limit; export backup ZIP to retrieve it.");return;}fileName=name;prefs.edit().putString("file",name).apply();loaded=true;opening=false;replaceText(text,false);edits.clear();lastSaved=text;updateHeader();status("Session opened");
        });}catch(IOException e){report("Unable to open session",e);main.post(()->opening=false);}});
    }
    private void deleteSession(String name){
        if(importing||opening)return;
        if(name.equals(fileName))fresh();
        disk.execute(()->{store.delete(name);main.post(()->status("Session deleted"));});
    }
    @Override protected void onStart(){super.onStart();active=true;}
    @Override protected void onStop(){active=false;epoch++;force=false;main.removeCallbacks(saver);save();if(tts!=null)tts.stop();super.onStop();}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(ui!=null){ui.overlay.setSelection(null);roiDraw=false;ui.area.setText("Area");ui.preview.post(this::startCamera);}}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putBoolean("paused",paused);out.putInt("exportType",exportType);out.putString("exportName",exportName);if(exportText!=null&&exportText.length()<16000)out.putString("exportText",exportText);}
    @Override protected void onDestroy(){
        dead=true;active=false;epoch++;translationRequest++;importGeneration++;main.removeCallbacks(saver);
        if(provider!=null)provider.unbindAll();if(cornerDialog!=null)cornerDialog.dismiss();
        if(tts!=null){tts.stop();tts.shutdown();}if(translator!=null)translator.close();
        analysis.shutdown();images.shutdown();disk.shutdown();closeRecognizersIfIdle();super.onDestroy();
    }
}
