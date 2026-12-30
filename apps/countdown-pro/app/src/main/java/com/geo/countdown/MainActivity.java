package com.geo.countdown;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.math.BigInteger;
import java.text.DateFormat;
import java.util.*;

public class MainActivity extends Activity {
    int bg=0xff101522,panel=0xff202a3c,mint=0xff54e6c1,muted=0xffb9c8dc,foreground=-1;
    static final int CAMERA_REQUEST=501,PROJECTION_REQUEST=502,EXPORT_REQUEST=503,OVERLAY_REQUEST=504;
    LinearLayout root,body,historyList;
    ScrollView scroll;
    final Map<String,TextView> historyRemaining=new HashMap<>();
    TextView status,fullSeconds,captureStatus,historySummary;
    EditText seconds,search;
    Ring ring;
    Handler h=new Handler(Looper.getMainLooper());
    Button start,pause,reset,stop;
    TaskStore store;
    int tab=0;
    String historySignature="";
    boolean armPending;
    String exportFormat="zip";
    int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    GradientDrawable shape(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color==-1?foreground:color);return t;}
    void add(View v){body.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    void space(int n){View v=new View(this);v.setMinimumHeight(dp(n));add(v);}
    Button button(String label,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(foreground);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x66ffffff),shape(panel,16),null));
        b.setOnClickListener(v->{v.animate().scaleX(.95f).scaleY(.95f).setDuration(80)
            .withEndAction(()->v.animate().scaleX(1).scaleY(1).setDuration(120).start()).start();action.run();});return b;
    }
    void primary(Button b){b.setTextColor(0xff101522);b.setBackground(new android.graphics.drawable.RippleDrawable(
        android.content.res.ColorStateList.valueOf(0x66000000),shape(mint,16),null));}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);add(l);return l;}
    void cell(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(4),dp(3),dp(4));l.addView(v,p);}
    void label(String s){add(text(s,13,muted));}
    EditText field(String hint,String value,int type,boolean multiline){
        EditText e=new EditText(this);e.setHint(hint);e.setHintTextColor(0xff8494ad);
        e.setTextColor(foreground);e.setTextSize(17);e.setSingleLine(!multiline);e.setInputType(type);
        if(multiline){e.setMinLines(2);e.setGravity(Gravity.TOP|Gravity.START);}
        e.setPadding(dp(12),dp(11),dp(12),dp(11));e.setBackground(shape(panel,12));e.setText(value);add(e);return e;
    }
    @Override public void onCreate(Bundle b){
        if(State.p(this).getBoolean("light_mode",false))setTheme(R.style.AppThemeLight);
        super.onCreate(b);store=TaskStore.get(this);store.migrateLegacy();
        if(b!=null){tab=b.getInt("tab",0);armPending=b.getBoolean("armPending");exportFormat=b.getString("exportFormat","zip");}
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(22),dp(20),dp(28));root.setBackgroundColor(bg);
        scroll.addView(root);setContentView(scroll);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars());
            root.setPadding(dp(20),x.top+dp(12),dp(20),x.bottom+dp(20));return i;
        });
        render();
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},3);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("tab",tab);b.putBoolean("armPending",armPending);b.putString("exportFormat",exportFormat);
    }
    void render(){
        boolean light=State.p(this).getBoolean("light_mode",false);
        bg=light?0xfff0f5f7:0xff101522;panel=light?0xffdce8ed:0xff202a3c;muted=light?0xff43566d:0xffb9c8dc;foreground=light?0xff132438:-1;mint=light?0xff087f69:0xff54e6c1;
        root.setBackgroundColor(bg);
        root.removeAllViews();ring=null;status=null;historyList=null;captureStatus=null;historySummary=null;historyRemaining.clear();historySignature="";
        root.addView(text("GEO / TIME STUDIO",13,mint));
        root.addView(text("Countdown Pro",32,-1));
        LinearLayout tabs=new LinearLayout(this);
        String[] names={"Timer","History","Settings"};
        for(int j=0;j<names.length;j++){
            final int index=j;Button b=button(names[j],()->{if(tab!=index){tab=index;render();}});
            if(tab==j)primary(b);cell(tabs,b);
        }
        root.addView(tabs);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);root.addView(body,new LinearLayout.LayoutParams(-1,-2));
        if(tab==0)timerPage();else if(tab==1)historyPage();else settingsPage();
        update();
        scroll.post(()->scroll.scrollTo(0,0));
    }
    void saveDraft(EditText e,String key){
        e.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                State.p(MainActivity.this).edit().putString(key,s.toString()).apply();
            }
            public void afterTextChanged(Editable e){}
        });
    }
    void timerPage(){
        status=text("READY",14,mint);add(status);
        ring=new Ring();body.addView(ring,new LinearLayout.LayoutParams(-1,dp(260)));
        fullSeconds=text("",13,muted);fullSeconds.setTextIsSelectable(true);add(fullSeconds);
        label("Duration (seconds)");
        seconds=field("Enter whole seconds",State.p(this).getString("draft_seconds","300"),android.text.InputType.TYPE_CLASS_NUMBER,false);
        seconds.setHorizontallyScrolling(true);saveDraft(seconds,"draft_seconds");
        LinearLayout presets=row();
        for(String s:new String[]{"60","300","900","3600"})cell(presets,button(s+"s",()->seconds.setText(s)));
        add(text("Whole seconds only. No fixed maximum duration.",12,muted));space(6);
        add(text("Sessions are saved on this phone.",13,mint));space(6);
        start=button("Start countdown",()->saveOrStart(true));primary(start);add(start);space(8);
        add(button("Save seconds for later",()->saveOrStart(false)));space(8);
        LinearLayout controls=row();
        pause=button("Pause",()->{
            TaskStore.Task t=store.active();if(t!=null)send("PAUSED".equals(t.status)?"resume":"pause",t);
        });
        reset=button("Reset",()->send("reset",store.active()));stop=button("Stop",()->send("stop",store.active()));
        cell(controls,pause);cell(controls,reset);cell(controls,stop);
        space(10);
        captureStatus=text(CaptureService.status(),13,muted);add(captureStatus);
        LinearLayout quick=row();
        cell(quick,button("Floating timer",this::toggleOverlay));
        cell(quick,button("Enable / stop capture",this::armOrStop));
        space(16);add(text("ALARM SETTINGS",13,mint));space(5);
        TextView volume=text("Alarm intensity • "+State.p(this).getInt("volume",100)+"%",16,-1);add(volume);
        SeekBar seek=new SeekBar(this);seek.setMax(100);seek.setProgress(State.p(this).getInt("volume",100));add(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){volume.setText("Alarm intensity • "+p+"%");State.p(MainActivity.this).edit().putInt("volume",p).apply();}
            public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}
        });
        Switch vib=new Switch(this);vib.setTextColor(foreground);vib.setText("Vibration");vib.setChecked(State.p(this).getBoolean("vibrate",true));
        vib.setOnCheckedChangeListener((v,c)->State.p(this).edit().putBoolean("vibrate",c).apply());add(vib);
        Spinner repeat=new Spinner(this);String[] options={"10 seconds","30 seconds","60 seconds","120 seconds"};
        int[] values={5,15,30,60};repeat.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,options));
        for(int j=0;j<4;j++)if(values[j]==State.p(this).getInt("repeat",30))repeat.setSelection(j);
        repeat.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){State.p(MainActivity.this).edit().putInt("repeat",values[pos]).apply();}
            public void onNothingSelected(AdapterView<?> p){}
        });
        add(text("Alarm duration",14,-1));add(repeat);
        add(button("System alarm volume",()->startActivity(new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS))));
        space(8);add(button("Enable precise background alarms",()->{
            if(Build.VERSION.SDK_INT>=31){
                try{startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}
                catch(Exception e){toast("Open Alarms & reminders in system settings.");}
            }else toast("Exact alarms supported.");
        }));
        space(6);add(button("Battery settings",()->{
            try{startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
            catch(Exception e){startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
        }));
    }
    void saveOrStart(boolean runNow){
        BigInteger n;
        try{n=SecondsMath.parseSeconds(seconds.getText().toString());}
        catch(RuntimeException e){seconds.setError("Enter a positive whole number of seconds.");return;}
        Runnable go=()->{
            // The synchronous SQLite write finishes before optional alarm or capture work.
            try{
                if(runNow)store.start(n);
                else store.saveForLater(n);
            }catch(RuntimeException e){
                android.util.Log.e("GeoCountdown","Local save failed",e);
                toast("Session not saved. Check available phone storage and try again.");return;
            }
            State.p(this).edit().putString("draft_seconds",n.toString()).commit();
            hideInput();
            if(runNow){
                update();toast("Countdown saved on this phone. View it in History.");
                resumeActiveTimer();
            }else{
                tab=1;render();toast("Session saved on this phone. Start it from History.");
            }
        };
        if(runNow)confirmReplace(()->{
            if((State.p(this).getBoolean("capture_screen",false)||State.p(this).getBoolean("capture_camera",false))&&!CaptureService.armed())
                new AlertDialog.Builder(this).setTitle("Capture is not enabled").setMessage("Start without images, or enable capture first to document this session.")
                    .setNegativeButton("Enable capture",(d,w)->armOrStop()).setPositiveButton("Start without capture",(d,w)->go.run()).show();
            else go.run();
        });else go.run();
    }
    void hideInput(){
        android.view.inputmethod.InputMethodManager input=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
        View focus=getCurrentFocus();
        if(input!=null&&focus!=null){input.hideSoftInputFromWindow(focus.getWindowToken(),0);focus.clearFocus();}
    }
    void confirmReplace(Runnable go){
        TaskStore.Task t=store.active();
        if(t!=null&&("RUNNING".equals(t.status)||"PAUSED".equals(t.status)))
            new AlertDialog.Builder(this).setTitle("Replace active countdown?")
                .setMessage("The current session remains saved in History. Only one timer can run at a time.")
                .setNegativeButton("Cancel",null).setPositiveButton("Start countdown",(d,w)->go.run()).show();
        else go.run();
    }
    void resumeActiveTimer(){
        try{TimerService.schedule(this);}
        catch(RuntimeException e){android.util.Log.w("GeoCountdown","Alarm scheduling failed; task saved",e);
            toast("Session saved, but precise alarm scheduling failed. Check Alarms & reminders.");}
        send("start",store.active());
    }
    void startSavedTask(String id){
        confirmReplace(()->{
            try{
                if(!store.startSaved(id)){toast("This task was already started or is unavailable.");return;}
            }catch(RuntimeException e){android.util.Log.e("GeoCountdown","Cannot start saved task",e);
                toast("Could not start this saved task. The local history is retained.");return;}
            TaskStore.Task active=store.active();
            if(active!=null)State.p(this).edit().putString("draft_seconds",active.seconds.toString()).commit();
            tab=0;render();resumeActiveTimer();
        });
    }
    void send(String action,TaskStore.Task t){
        Intent i=new Intent(this,TimerService.class).setAction(action);
        if(t!=null)i.putExtra("task_id",t.id);
        try{startForegroundService(i);}
        catch(RuntimeException e){toast("Timer saved. Background service could not start; check Android settings.");}
    }
    void historyPage(){
        add(text("SESSION HISTORY",13,mint));space(5);
        search=field("Search seconds, date or status","",android.text.InputType.TYPE_CLASS_TEXT,false);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){historySignature="";updateHistory();}
            public void afterTextChanged(Editable e){}
        });
        LinearLayout exp=row();
        cell(exp,button("Export",this::chooseExport));cell(exp,button("Capture storage",this::storageDialog));
        historySummary=text("",14,mint);add(historySummary);space(8);
        historyList=new LinearLayout(this);historyList.setOrientation(LinearLayout.VERTICAL);add(historyList);
    }
    String remainingLabel(TaskStore.Task t){return "Remaining: "+State.format(State.remaining(this,t))+" seconds";}
    void updateHistory(){
        if(historyList==null)return;
        List<TaskStore.Task> list=store.history();StringBuilder sig=new StringBuilder();
        String query=search==null?"":search.getText().toString().trim().toLowerCase(Locale.ROOT);
        sig.append(query);
        for(TaskStore.Task t:list)sig.append(t.id).append(':').append(t.revision).append(';');
        if(sig.toString().equals(historySignature)&&historyList.getChildCount()>0){
            for(TaskStore.Task t:list)if("RUNNING".equals(t.status)){
                TextView remaining=historyRemaining.get(t.id);if(remaining!=null)remaining.setText(remainingLabel(t));
            }return;
        }
        historySignature=sig.toString();historyList.removeAllViews();historyRemaining.clear();
        int running=0;for(TaskStore.Task t:list)if("RUNNING".equals(t.status))running++;
        historySummary.setText(list.size()+" local sessions • "+running+" running");
        if(list.isEmpty()){historyList.addView(text("No sessions yet. Enter seconds and start the countdown.",16,muted));return;}
        for(TaskStore.Task t:list){
            if(!(t.seconds+" "+t.status+" "+date(t.created)).toLowerCase(Locale.ROOT).contains(query))continue;
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(14),dp(12),dp(14),dp(12));card.setBackground(shape(panel,16));
            card.addView(text(t.seconds+" seconds",22,-1));card.addView(text(TaskPresentation.statusLabel(t.status),14,mint));
            TextView remaining=text(remainingLabel(t),14,-1);remaining.setTextIsSelectable(true);card.addView(remaining);
            historyRemaining.put(t.id,remaining);card.addView(text("Created: "+date(t.created),12,muted));
            if(t.finished!=0)card.addView(text("Finished: "+date(t.finished),12,muted));
            if("SAVED".equals(t.status)){Button launch=button("Start saved countdown",()->startSavedTask(t.id));primary(launch);card.addView(launch);}
            card.addView(button("View session & captures",()->showTask(t.id)));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(10));historyList.addView(card,p);
        }
    }
    String date(long v){return DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(v));}
    void showTask(String id){
        TaskStore.Task t=store.find(id);if(t==null)return;
        ScrollView sc=new ScrollView(this);LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(18),dp(8),dp(18),dp(12));sc.addView(content);
        List<TaskStore.Event> events=store.events(id);
        content.addView(text("Status: "+t.status+"\n"+remainingLabel(t)+"\nCreated: "+date(t.created)
            +(t.finished>0?"\nFinished: "+date(t.finished):"")+"\nTracked active seconds: "+SessionReport.activeSeconds(this,t,events),15,-1));
        if(events.isEmpty())content.addView(text("No event timeline (saved or from an earlier release).",14,muted));
        for(TaskStore.Event e:events){
            content.addView(text(e.kind+" • "+date(e.wall)+" • "+State.format(e.remaining)+" seconds",14,mint));
            content.addView(text("Screen: "+e.screenStatus+" • Camera: "+e.cameraStatus,13,-1));
            if(!e.screenPath.isEmpty())content.addView(button("View screenshot",()->viewImage(e.screenPath,e.screenTime)));
            if(!e.cameraPath.isEmpty())content.addView(button("View camera image",()->viewImage(e.cameraPath,e.cameraTime)));
            if(!e.screenPath.isEmpty()&&!e.cameraPath.isEmpty())content.addView(button("View combined images",()->viewCombined(e)));
        }
        new AlertDialog.Builder(this).setTitle(t.seconds+" seconds").setView(sc).setNegativeButton("Close",null)
            .setPositiveButton("Use again",(d,w)->{State.p(this).edit().putString("draft_seconds",t.seconds.toString()).apply();tab=0;render();}).show();
    }
    void viewImage(String path,long when){
        java.io.File f=SessionReport.resolve(this,path);
        if(f==null||!f.isFile()){toast("Image unavailable.");return;}
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=2;
        Bitmap b=BitmapFactory.decodeFile(f.getAbsolutePath(),opts);if(b==null){toast("Unable to read image.");return;}
        ImageView image=new ImageView(this);image.setAdjustViewBounds(true);image.setImageBitmap(b);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle(date(when)).setView(image).setPositiveButton("Close",null).create();
        dlg.setOnDismissListener(v->{image.setImageDrawable(null);b.recycle();});dlg.show();
    }
    void viewCombined(TaskStore.Event e){
        java.io.File a=SessionReport.resolve(this,e.screenPath),b=SessionReport.resolve(this,e.cameraPath);
        if(a==null||b==null||!a.isFile()||!b.isFile()){toast("One of the images is unavailable.");return;}
        BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=2;
        Bitmap left=BitmapFactory.decodeFile(a.getAbsolutePath(),o),right=BitmapFactory.decodeFile(b.getAbsolutePath(),o);
        if(left==null||right==null){if(left!=null)left.recycle();if(right!=null)right.recycle();toast("Image unavailable.");return;}
        LinearLayout pair=new LinearLayout(this);
        ImageView l=new ImageView(this),r=new ImageView(this);l.setAdjustViewBounds(true);r.setAdjustViewBounds(true);l.setImageBitmap(left);r.setImageBitmap(right);
        pair.addView(l,new LinearLayout.LayoutParams(0,-2,1));pair.addView(r,new LinearLayout.LayoutParams(0,-2,1));
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle(e.kind+" • Screen / Camera").setView(pair).setPositiveButton("Close",null).create();
        dlg.setOnDismissListener(d->{l.setImageDrawable(null);r.setImageDrawable(null);left.recycle();right.recycle();});dlg.show();
    }
    void toggleOverlay(){
        if(State.p(this).getBoolean("overlay_enabled",false)&&android.provider.Settings.canDrawOverlays(this)){
            State.p(this).edit().putBoolean("overlay_enabled",false).apply();toast("Floating timer disabled.");return;
        }
        if(!android.provider.Settings.canDrawOverlays(this)){
            try{startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),OVERLAY_REQUEST);}
            catch(RuntimeException e){toast("Enable Display over other apps in Android Settings.");}return;
        }
        State.p(this).edit().putBoolean("overlay_enabled",true).apply();toast("Floating timer enabled for active countdowns.");
        TaskStore.Task t=store.active();if(t!=null&&("RUNNING".equals(t.status)||"PAUSED".equals(t.status)))send("restore",t);
    }
    void settingSwitch(String label,String key,boolean def){
        Switch s=new Switch(this);s.setTextColor(foreground);s.setText(label);s.setChecked(State.p(this).getBoolean(key,def));
        s.setOnCheckedChangeListener((v,c)->{
            State.p(this).edit().putBoolean(key,c).apply();
            if((key.equals("capture_screen")||key.equals("capture_camera")||key.equals("camera_front"))&&CaptureService.armed()){
                stopService(new Intent(this,CaptureService.class));toast("Capture stopped. Re-enable to apply the new source.");
            }
        });add(s);
    }
    void settingSlider(String label,String key,int low,int high,int def){
        TextView value=text(label+" • "+State.p(this).getInt(key,def),14,-1);add(value);
        SeekBar bar=new SeekBar(this);bar.setMax(high-low);bar.setProgress(Math.max(0,Math.min(high-low,State.p(this).getInt(key,def)-low)));add(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){int n=p+low;value.setText(label+" • "+n);if(user)State.p(MainActivity.this).edit().putInt(key,n).apply();}
            public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}
        });
    }
    void settingsPage(){
        add(text("FLOATING TIMER",13,mint));space(6);
        add(button("Enable / disable floating countdown",this::toggleOverlay));
        settingSwitch("Compact floating timer","overlay_compact",false);
        settingSwitch("Lock position","overlay_locked",false);
        settingSwitch("Snap to screen edge","overlay_snap",true);
        settingSlider("Overlay size (dp)","overlay_size",144,240,176);
        settingSlider("Opacity (%)","overlay_opacity",50,100,95);
        LinearLayout colors=row();
        cell(colors,button("Mint",()->State.p(this).edit().putInt("ring_color",0xff54e6c1).apply()));
        cell(colors,button("Blue",()->State.p(this).edit().putInt("ring_color",0xff64b5ff).apply()));
        cell(colors,button("Amber",()->State.p(this).edit().putInt("ring_color",0xffffc66d).apply()));
        space(12);add(text("AUTOMATED VISUAL CAPTURE",13,mint));space(6);
        add(text("Opt in before starting. Android asks for screen-sharing and camera permissions. Only event images are saved locally. Stop capture any time from its notification.",14,muted));
        settingSwitch("Capture screen on session events","capture_screen",false);
        settingSwitch("Capture camera on session events","capture_camera",false);
        settingSwitch("Front camera (off = rear)","camera_front",true);
        settingSwitch("Also capture on Stop and Reset","capture_extra",false);
        settingSwitch("PNG instead of JPEG","capture_png",false);
        settingSwitch("Timestamp watermark","capture_watermark",false);
        settingSlider("Maximum image edge (px)","capture_resolution",640,2560,1920);
        settingSlider("JPEG quality (%)","capture_quality",60,100,90);
        captureStatus=text(CaptureService.status(),14,mint);add(captureStatus);
        add(button("Enable / stop capture",this::armOrStop));space(5);
        add(button("Manual session capture",()->{if(!CaptureService.armed()){toast("Enable capture first.");return;}if(store.active()==null){toast("Start a session first.");return;}store.manual();toast("Capture requested.");}));
        add(button("Capture diagnostics",()->new AlertDialog.Builder(this).setTitle("Diagnostics").setMessage(
            CaptureService.status()+"\nOverlay permission: "+android.provider.Settings.canDrawOverlays(this)+"\nCamera permission: "+(checkSelfPermission(android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)
            +"\nAvailable storage: "+getFilesDir().getUsableSpace()/1048576+" MiB\nAndroid API: "+Build.VERSION.SDK_INT+"\nNo network access. Protected screens may appear blank.").setPositiveButton("Close",null).show()));
        add(button("Capture storage / retention",this::storageDialog));
        int retain=State.p(this).getInt("retention_days",0);
        add(button("Automatic retention: "+(retain==0?"Keep all":retain+" days"),()->new AlertDialog.Builder(this).setTitle("Automatic image retention")
            .setMessage("When the app is opened with capture off, images older than the selected period are removed. Session events are preserved.")
            .setItems(new String[]{"Keep all images","7 days","30 days","90 days"},(d,w)->{
                State.p(this).edit().putInt("retention_days",new int[]{0,7,30,90}[w]).apply();render();}).show()));
        space(10);add(text("APPEARANCE",13,mint));
        Switch light=new Switch(this);light.setText("Light theme");light.setChecked(State.p(this).getBoolean("light_mode",false));
        light.setTextColor(foreground);light.setOnCheckedChangeListener((v,c)->{State.p(this).edit().putBoolean("light_mode",c).apply();recreate();});add(light);
        space(10);add(text("LOCAL STORAGE",13,mint));
        add(button("Export session history",this::chooseExport));
        add(button("Export settings backup",()->export("settings")));
        add(button("Restore settings backup",()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE);
            try{startActivityForResult(i,505);}catch(RuntimeException e){toast("No file picker available.");}
        }));
    }
    void armOrStop(){
        if(CaptureService.armed()){
            stopService(new Intent(this,CaptureService.class));toast("Capture stopped.");return;
        }
        if(!State.p(this).getBoolean("capture_screen",false)&&!State.p(this).getBoolean("capture_camera",false)){
            tab=2;render();toast("Choose screen capture and/or camera capture first.");return;
        }
        new AlertDialog.Builder(this).setTitle("Enable event capture?")
            .setMessage("Screenshots and camera photos may contain sensitive information. Images stay on this device unless you export them. A visible notification remains while armed. Capture stops at session completion or Stop; you can disable it at any time.")
            .setNegativeButton("Cancel",null).setPositiveButton("Enable",(d,w)->{
                armPending=true;
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},506);return;
                }continueArm();
            }).show();
    }
    void continueArm(){
        if(!getSystemService(NotificationManager.class).areNotificationsEnabled()){armPending=false;toast("Enable notifications in Android Settings before capture.");return;}
        if(State.p(this).getBoolean("capture_camera",false)&&checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.CAMERA},CAMERA_REQUEST);return;
        }requestProjection();
    }
    void requestProjection(){
        if(State.p(this).getBoolean("capture_screen",false)){
            android.media.projection.MediaProjectionManager manager=getSystemService(android.media.projection.MediaProjectionManager.class);
            try{startActivityForResult(manager.createScreenCaptureIntent(),PROJECTION_REQUEST);}
            catch(RuntimeException e){launchCapture(null);}
        }else launchCapture(null);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==CAMERA_REQUEST&&armPending)requestProjection();
        if(request==506&&armPending){
            if(grants.length>0&&grants[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)continueArm();
            else{armPending=false;toast("Capture needs visible notifications. Countdown remains available.");}
        }
    }
    void launchCapture(Intent projection){
        armPending=false;
        boolean camera=State.p(this).getBoolean("capture_camera",false)&&checkSelfPermission(android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED;
        if(projection==null&&!camera){toast("No capture permission granted.");return;}
        Intent i=new Intent(this,CaptureService.class).setAction(CaptureService.ARM).putExtra("camera",camera).putExtra("screen",projection!=null);
        if(projection!=null)i.putExtra("projection",projection);
        try{
            startForegroundService(i);toast("Enabling capture — wait for the capture notification before starting.");
        }catch(RuntimeException e){toast("Capture cannot start here. Return to the timer and try again.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==OVERLAY_REQUEST){if(android.provider.Settings.canDrawOverlays(this)){
            State.p(this).edit().putBoolean("overlay_enabled",true).apply();TaskStore.Task t=store.active();if(t!=null&&("RUNNING".equals(t.status)||"PAUSED".equals(t.status)))send("restore",t);
            toast("Floating timer enabled.");
        }return;}
        if(request==PROJECTION_REQUEST&&armPending){launchCapture(result==RESULT_OK?data:null);return;}
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(request==EXPORT_REQUEST){
            Uri uri=data.getData();String format=exportFormat;
            new Thread(()->{try(java.io.OutputStream out=getContentResolver().openOutputStream(uri)){
                if(out==null)throw new java.io.IOException("No output");SessionReport.write(this,out,format);
                runOnUiThread(()->toast("Export saved."));
            }catch(Exception e){runOnUiThread(()->toast("Export failed: "+e.getMessage()));}},"GeoExport").start();
        }else if(request==505){
            Uri uri=data.getData();new AlertDialog.Builder(this).setTitle("Restore settings?")
                .setMessage("Replace appearance and alarm preferences. Capture permissions are never restored automatically.")
                .setNegativeButton("Cancel",null).setPositiveButton("Restore",(d,w)->{
                    try(java.io.InputStream in=getContentResolver().openInputStream(uri)){SessionReport.restore(this,in);recreate();toast("Settings restored.");}
                    catch(Exception e){toast("Invalid settings backup.");}
                }).show();
        }
    }
    void chooseExport(){
        new AlertDialog.Builder(this).setTitle("Export local history").setItems(new String[]{"ZIP with images + reports","CSV","JSON","HTML"},(d,w)->export(new String[]{"zip","csv","json","html"}[w])).show();
    }
    void export(String format){
        exportFormat=format;String ext=format.equals("settings")?"json":format;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(ext.equals("zip")?"application/zip":ext.equals("json")?"application/json":ext.equals("csv")?"text/csv":"text/html")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"GeoCountdown_"+format+"_"+System.currentTimeMillis()+"."+ext);
        try{startActivityForResult(i,EXPORT_REQUEST);}catch(RuntimeException e){toast("No file picker available.");}
    }
    void storageDialog(){
        new AlertDialog.Builder(this).setTitle("Delete older capture images")
            .setMessage("Images are private and kept until you delete them. Event history is retained. Export important images first.")
            .setItems(new String[]{"Older than 7 days","Older than 30 days","Older than 90 days","All saved images"},(d,w)->{
                final int days=new int[]{7,30,90,0}[w];
                new AlertDialog.Builder(this).setTitle("Confirm deletion?").setMessage("This cannot be undone. Session records are kept.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Delete",(a,b)->{
                        if(CaptureService.armed()){toast("Stop capture before deleting images.");return;}
                        int n=SessionReport.purge(this,days);toast(n+" image(s) deleted.");
                    }).show();
            }).setNegativeButton("Close",null).show();
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    final Runnable refresh=new Runnable(){public void run(){update();h.postDelayed(this,tab==0?250:1000);}};
    void update(){
        if(store==null)return;
        if(tab==0&&ring!=null){
            TaskStore.Task t=store.active();
            String m=t==null?"READY":t.status;
            status.setText("COMPLETED".equals(m)?"TIME IS UP":m);
            pause.setText("PAUSED".equals(m)?"Resume":"Pause");
            pause.setEnabled("PAUSED".equals(m)||"RUNNING".equals(m));reset.setEnabled(t!=null);stop.setEnabled(t!=null);
            BigInteger rem=State.remaining(this,t),total=t==null?BigInteger.ZERO:SecondsMath.ms(t.seconds);
            ring.set(rem,total,"COMPLETED".equals(m));
            String s=State.format(rem);fullSeconds.setVisibility(s.length()>18?View.VISIBLE:View.GONE);
            if(s.length()>18)fullSeconds.setText(s+" seconds");
        }else if(tab==1&&historyList!=null)updateHistory();
        if(captureStatus!=null)captureStatus.setText(CaptureService.status());
    }
    @Override protected void onResume(){
        super.onResume();h.removeCallbacks(refresh);refresh.run();
        int retention=State.p(this).getInt("retention_days",0);
        if(retention>0&&!CaptureService.armed())new Thread(()->SessionReport.purge(this,retention),"GeoRetention").start();
        TaskStore.Task t=store.active();
        if(t!=null&&("RUNNING".equals(t.status)||"PAUSED".equals(t.status)||t.alarmUntil>System.currentTimeMillis())){
            try{TimerService.schedule(this);}
            catch(RuntimeException e){android.util.Log.w("GeoCountdown","Restore alarm scheduling failed",e);}
            send("restore",t);
        }
    }
    @Override protected void onPause(){h.removeCallbacks(refresh);super.onPause();}
    class Ring extends View{
        Paint p=new Paint(3);BigInteger rem=BigInteger.ZERO,total=BigInteger.ZERO;boolean completed;
        Ring(){super(MainActivity.this);setContentDescription("Countdown remaining seconds");}
        void set(BigInteger r,BigInteger t,boolean c){rem=r;total=t;completed=c;invalidate();}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(22);if(r<=0)return;
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(12));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(panel);c.drawCircle(x,y,r,p);
            p.setColor(completed?0xffff647c:State.p(MainActivity.this).getInt("ring_color",mint));
            c.drawArc(x-r,y-r,x+r,y+r,-90,360*SecondsMath.fraction(rem,total),false,p);
            if(completed){p.setAlpha((int)(125+100*Math.sin(SystemClock.elapsedRealtime()/180.0)));c.drawCircle(x,y,r+dp(8),p);p.setAlpha(255);}
            p.setStyle(Paint.Style.FILL);p.setColor(foreground);p.setTypeface(Typeface.create("sans-serif-medium",0));p.setTextAlign(Paint.Align.CENTER);
            String s=State.format(rem);if(s.length()>18)s=s.substring(0,15)+"…";
            p.setTextSize(dp(37));if(p.measureText(s)>r*1.7f)p.setTextSize(p.getTextSize()*r*1.7f/p.measureText(s));
            c.drawText(s,x,y+dp(8),p);p.setTextSize(dp(12));p.setColor(muted);c.drawText("SECONDS REMAINING",x,y+dp(34),p);
        }
    }
}
