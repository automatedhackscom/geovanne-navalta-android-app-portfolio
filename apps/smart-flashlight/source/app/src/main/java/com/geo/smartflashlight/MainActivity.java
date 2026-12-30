package com.geo.smartflashlight;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Native UI: no external SDKs, WebViews, network access, or advertising. */
public final class MainActivity extends Activity {
    private static final int BG=0xff0b111a, PANEL=0xff121d2b, INSET=0xff1b2a3b,
        BORDER=0xff27374c, GOLD=0xffffd36e, WHITE=0xfff4f6fa, MUTED=0xffa7b5c9,
        GREEN=0xff83e6ac, RED=0xffff9c9c;
    private static final int REQUEST_PERMISSIONS=71;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Engine.Config config;
    private LinearLayout page, modeSections, rulesList, darknessCard, scheduleCard, blinkCard,
            motionCard, shakeCard, rulesCard;
    private TextView status, badge, luxValue, batteryValue, remainingValue, modeLive, strengthLabel, hardwareLabel;
    private TextView startTime,endTime;
    private Button action;
    private ImageView lamp;
    private Spinner mode;
    private SeekBar strength;
    private EditText low,high,enter,exit,onSeconds,offSeconds,motionSeconds,shakeThreshold,timer,battery;
    private Switch awake,boot;
    private boolean pendingStart,permissionFlow,visible;
    private int knownStrength=1;
    private final Runnable refresh=new Runnable(){
        @Override public void run(){if(!visible)return;renderStatus();handler.postDelayed(this,350);}
    };
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        config=SettingsStore.load(this);
        build();
        inspectHardware();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int fill,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private void ripple(View v,int fill,int stroke,int radius){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(fill,stroke,radius),null));
    }
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    private LinearLayout row(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    private void add(LinearLayout parent,View v){parent.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    private void gap(LinearLayout l,int height){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
    private TextView text(String s,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setIncludeFontPadding(true);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return t;
    }
    private TextView headline(String s){return text(s,18,WHITE,true);}
    private TextView note(String s){TextView t=text(s,13,MUTED,false);t.setLineSpacing(dp(2),1);return t;}
    private TextView big(String s){return text(s,24,WHITE,true);}
    private LinearLayout card(LinearLayout parent,String title,String subtitle){
        LinearLayout l=column();l.setPadding(dp(16),dp(16),dp(16),dp(16));l.setBackground(shape(PANEL,BORDER,20));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(14);parent.addView(l,p);
        if(title!=null){add(l,headline(title));if(subtitle!=null){gap(l,3);add(l,note(subtitle));}gap(l,13);}
        return l;
    }
    private Button button(String s,boolean primary){
        Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium",0));b.setTextColor(primary?BG:WHITE);
        b.setMinimumHeight(dp(49));b.setPadding(dp(16),dp(9),dp(16),dp(9));
        ripple(b,primary?GOLD:INSET,primary?0:BORDER,14);return b;
    }
    private EditText numeric(LinearLayout parent,String label,long value){
        add(parent,text(label,13,MUTED,true));gap(parent,4);
        EditText e=new EditText(this);e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(Long.toString(value));e.setTextColor(WHITE);e.setTextSize(16);
        e.setPadding(dp(12),dp(9),dp(12),dp(9));e.setBackground(shape(INSET,BORDER,12));
        e.setMinHeight(dp(45));add(parent,e);gap(parent,10);return e;
    }
    private LinearLayout pair(LinearLayout parent,LinearLayout a,LinearLayout b){
        LinearLayout r=row();r.setGravity(Gravity.TOP);
        r.addView(a,new LinearLayout.LayoutParams(0,-2,1));
        View spacer=new View(this);r.addView(spacer,new LinearLayout.LayoutParams(dp(10),1));
        r.addView(b,new LinearLayout.LayoutParams(0,-2,1));add(parent,r);return r;
    }
    private Switch toggle(LinearLayout parent,String label,String desc,boolean checked){
        LinearLayout r=row();LinearLayout words=column();add(words,text(label,15,WHITE,true));add(words,note(desc));
        r.addView(words,new LinearLayout.LayoutParams(0,-2,1));Switch s=new Switch(this);s.setChecked(checked);
        s.setContentDescription(label);r.addView(s);add(parent,r);gap(parent,12);return s;
    }
    private void build(){
        LinearLayout root=column();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                android.graphics.Insets ime=insets.getInsets(WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));
            }else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        page=column();page.setPadding(dp(18),dp(18),dp(18),dp(14));
        page.setFocusableInTouchMode(true);
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout title=row();LinearLayout names=column();
        add(names,text("GEO SMART LIGHT",11,GOLD,true));
        add(names,text("Flashlight",31,WHITE,true));title.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        badge=text("READY",12,MUTED,true);badge.setPadding(dp(11),dp(6),dp(11),dp(6));
        badge.setBackground(shape(INSET,BORDER,24));title.addView(badge);add(page,title);gap(page,16);

        LinearLayout hero=card(page,null,null);
        LinearLayout heroRow=row();
        lamp=new ImageView(this);lamp.setImageResource(R.drawable.ic_launcher);
        lamp.setBackground(shape(INSET,BORDER,22));lamp.setPadding(dp(4),dp(4),dp(4),dp(4));
        lamp.setContentDescription("Flashlight status");
        heroRow.addView(lamp,new LinearLayout.LayoutParams(dp(90),dp(90)));
        LinearLayout heroCopy=column();heroCopy.setPadding(dp(16),0,0,0);
        modeLive=text("STANDBY",12,GOLD,true);add(heroCopy,modeLive);
        status=big("Ready to start");add(heroCopy,status);
        remainingValue=note("No active timer");add(heroCopy,remainingValue);
        heroRow.addView(heroCopy,new LinearLayout.LayoutParams(0,-2,1));add(hero,heroRow);gap(hero,15);
        LinearLayout m1=column(),m2=column();
        luxValue=big("—");batteryValue=big("—");
        add(m1,note("AMBIENT LIGHT"));add(m1,luxValue);
        add(m2,note("BATTERY"));add(m2,batteryValue);
        m1.setPadding(dp(12),dp(10),dp(12),dp(10));m2.setPadding(dp(12),dp(10),dp(12),dp(10));
        m1.setBackground(shape(INSET,0,12));m2.setBackground(shape(INSET,0,12));pair(hero,m1,m2);

        LinearLayout controls=card(page,"Lighting mode","Choose one mode, customize its behavior, then start.");
        mode=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,Engine.MODES);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mode.setAdapter(adapter);mode.setSelection(config.mode);mode.setContentDescription("Automation mode");
        mode.setBackground(shape(INSET,BORDER,12));mode.setPadding(dp(14),dp(8),dp(14),dp(8));mode.setMinimumHeight(dp(48));add(controls,mode);
        gap(controls,12);
        strengthLabel=text("Intensity  •  "+config.brightness+"%",14,WHITE,true);add(controls,strengthLabel);
        strength=new SeekBar(this);strength.setMax(99);strength.setProgress(config.brightness-1);
        strength.setContentDescription("Flashlight intensity");
        strength.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar b,int p,boolean user){strengthLabel.setText("Intensity  •  "+(p+1)+"%");}
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){}
        });add(controls,strength);
        hardwareLabel=note("Checking device compatibility…");add(controls,hardwareLabel);

        modeSections=column();add(page,modeSections);
        darknessCard=card(modeSections,"Darkness detection","Stable thresholds and a minimum dwell time reduce rapid on/off cycling.");
        LinearLayout a=column(),b=column();low=numeric(a,"Switch ON at ≤ lux",config.low);high=numeric(b,"Switch OFF at ≥ lux",config.high);pair(darknessCard,a,b);
        a=column();b=column();enter=numeric(a,"Dark delay (sec)",config.enterDelay);exit=numeric(b,"Bright delay (sec)",config.exitDelay);pair(darknessCard,a,b);
        add(darknessCard,note("Keep the light sensor uncovered. Reflected flashlight light may still influence readings."));
        scheduleCard=card(modeSections,"Daily schedule","Repeats each day, including overnight windows.");
        a=column();b=column();add(a,note("TURN ON"));add(b,note("TURN OFF"));
        Button start=button(Engine.time(config.start),false),end=button(Engine.time(config.end),false);
        startTime=start;endTime=end;
        start.setOnClickListener(v->pickTime(config.start,m->{config.start=m;startTime.setText(Engine.time(m));}));
        end.setOnClickListener(v->pickTime(config.end,m->{config.end=m;endTime.setText(Engine.time(m));}));
        add(a,start);add(b,end);pair(scheduleCard,a,b);
        add(scheduleCard,note("A schedule works only while the automation service is running. Equal times are not allowed."));
        blinkCard=card(modeSections,"Blink intervals","Minimum one second per interval for slower, controlled flashes.");
        a=column();b=column();onSeconds=numeric(a,"On (seconds)",config.onSeconds);offSeconds=numeric(b,"Off (seconds)",config.offSeconds);pair(blinkCard,a,b);
        shakeCard=card(modeSections,"Shake sensitivity","Shake the phone to toggle the light. Higher values need a stronger shake.");
        shakeThreshold=numeric(shakeCard,"Acceleration threshold (m/s²)",config.shakeSensitivity);
        motionCard=card(modeSections,"Motion activation","Movement detected by the accelerometer turns the light on temporarily.");
        motionSeconds=numeric(motionCard,"Hold after motion (seconds)",config.motionSeconds);
        rulesCard=card(modeSections,"Custom rules","All selected conditions in a rule must match. Matching OFF rules override ON rules; no match keeps the light off.");
        rulesList=column();add(rulesCard,rulesList);renderRules();
        Button addRule=button("+ Add rule",false);addRule.setOnClickListener(v->editRule(-1));add(rulesCard,addRule);

        LinearLayout session=card(page,"Session timer","Optional automatic stop for every mode; Countdown mode requires a duration.");
        timer=numeric(session,"Duration in seconds (0 = no limit)",config.timerSeconds);
        LinearLayout shortcuts=row();
        int[] durations={60,300,1800,3600};String[] labels={"1m","5m","30m","1h"};
        for(int i=0;i<durations.length;i++){
            final int duration=durations[i];Button shortcut=button(labels[i],false);shortcut.setTextSize(13);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.rightMargin=dp(i==durations.length-1?0:6);
            shortcuts.addView(shortcut,p);shortcut.setOnClickListener(v->timer.setText(Integer.toString(duration)));
        }add(session,shortcuts);

        LinearLayout safety=card(page,"Protection & background","Safety conditions override all lighting modes.");
        battery=numeric(safety,"Stop below battery percentage",config.minimumBattery);
        awake=toggle(safety,"Locked-screen monitoring","Keeps the CPU awake during automation. Uses more battery; device restrictions still apply.",config.keepAwake);
        boot=toggle(safety,"Resume reminder after reboot","Shows a notification to reopen the app and restart an interrupted session.",config.resumeReminder);
        add(safety,note("Heat protection is always enabled. The session stops if Android reports severe thermal stress or battery temperature reaches 48°C."));
        Button system=button("Open app battery settings",false);
        system.setOnClickListener(v->{
            try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
            catch(RuntimeException e){Toast.makeText(this,"Open Settings → Apps → Geo Smart Flashlight",Toast.LENGTH_LONG).show();}
        });add(safety,system);
        gap(safety,8);Button save=button("Save settings for next start",false);
        save.setOnClickListener(v->{if(collect()){SettingsStore.save(this,config);Toast.makeText(this,"Settings saved",Toast.LENGTH_SHORT).show();}});add(safety,save);

        LinearLayout footer=row();footer.setPadding(dp(18),dp(10),dp(18),dp(12));footer.setBackgroundColor(PANEL);
        action=button("Start flashlight",true);footer.addView(action,new LinearLayout.LayoutParams(-1,-2));
        action.setOnClickListener(v->{if(LightService.state.running || pendingStart)stop();else startClicked();});add(root,footer);
        setContentView(root);root.requestApplyInsets();
        mode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> p,View view,int position,long id){
                config.mode=position;showMode(position);updateAction();
            }
            @Override public void onNothingSelected(AdapterView<?> p){}
        });showMode(config.mode);
    }
    private void showMode(int m){
        darknessCard.setVisibility(m==Engine.DARK||m==Engine.COMBINED||m==Engine.RULES?View.VISIBLE:View.GONE);
        scheduleCard.setVisibility(m==Engine.SCHEDULE||m==Engine.COMBINED?View.VISIBLE:View.GONE);
        blinkCard.setVisibility(m==Engine.BLINK?View.VISIBLE:View.GONE);
        shakeCard.setVisibility(m==Engine.SHAKE?View.VISIBLE:View.GONE);
        motionCard.setVisibility(m==Engine.MOTION||m==Engine.RULES?View.VISIBLE:View.GONE);
        rulesCard.setVisibility(m==Engine.RULES?View.VISIBLE:View.GONE);
    }
    private interface TimeConsumer{void set(int minutes);}
    private void pickTime(int current,TimeConsumer callback){
        new TimePickerDialog(this,(v,h,m)->callback.set(h*60+m),current/60,current%60,true).show();
    }
    private String describe(Engine.Rule r){
        StringBuilder b=new StringBuilder(r.on?"Turn ON":"Turn OFF");
        if(r.time)b.append(" · ").append(Engine.time(r.start)).append("–").append(Engine.time(r.end));
        if(r.dark)b.append(" · Dark");
        if(r.motion)b.append(" · Movement");
        b.append(" · Battery ≥ ").append(r.minBattery).append('%');return b.toString();
    }
    private void renderRules(){
        rulesList.removeAllViews();
        if(config.rules.isEmpty()){add(rulesList,note("No custom rules. Add at least one ON rule to activate the flashlight."));gap(rulesList,10);}
        for(int i=0;i<config.rules.size();i++){
            final int index=i;Button item=button(describe(config.rules.get(i))+"  ›",false);item.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            item.setTextSize(13);item.setOnClickListener(v->editRule(index));add(rulesList,item);gap(rulesList,8);
        }
    }
    private void editRule(int index){
        Engine.Rule r=index<0?new Engine.Rule():Engine.Rule.decode(config.rules.get(index).encode());
        LinearLayout box=column();box.setPadding(dp(20),dp(10),dp(20),dp(10));
        Switch sTime=toggle(box,"Time window","Use a daily start and end time.",r.time);
        LinearLayout a=column(),b=column();Button s=button(Engine.time(r.start),false),e=button(Engine.time(r.end),false);
        s.setOnClickListener(v->pickTime(r.start,m->{r.start=m;s.setText(Engine.time(m));}));
        e.setOnClickListener(v->pickTime(r.end,m->{r.end=m;e.setText(Engine.time(m));}));
        add(a,s);add(b,e);pair(box,a,b);gap(box,8);
        Switch sDark=toggle(box,"Darkness","Uses shared light thresholds.",r.dark);
        Switch sMotion=toggle(box,"Recent motion","Uses the motion hold duration.",r.motion);
        EditText min=numeric(box,"Minimum battery percentage",r.minBattery);
        Switch turnOn=toggle(box,"Turn flashlight ON","Turn this off to make an overriding OFF rule.",r.on);
        ScrollView sc=new ScrollView(this);sc.addView(box);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(index<0?"New rule":"Edit rule")
            .setView(sc).setPositiveButton("Save",null).setNegativeButton("Cancel",null);
        if(index>=0)builder.setNeutralButton("Delete",(d,w)->{config.rules.remove(index);renderRules();});
        AlertDialog dialog=builder.create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                r.time=sTime.isChecked();r.dark=sDark.isChecked();r.motion=sMotion.isChecked();r.on=turnOn.isChecked();
                r.minBattery=(int)number(min,0,100,"Rule battery");
                if(r.time&&r.start==r.end){Toast.makeText(this,"Choose different start and end times",Toast.LENGTH_SHORT).show();return;}
                if(index<0)config.rules.add(r);else config.rules.set(index,r);
                renderRules();dialog.dismiss();
            }catch(IllegalArgumentException ex){Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();}
        });
    }
    private long number(EditText e,long min,long max,String name){
        try{
            long result=Long.parseLong(e.getText().toString().trim());
            if(result<min||result>max)throw new NumberFormatException();
            e.setError(null);return result;
        }catch(NumberFormatException ex){String m=name+" must be "+min+"–"+max;e.setError(m);throw new IllegalArgumentException(m);}
    }
    private boolean collect(){
        try{
            config.mode=mode.getSelectedItemPosition();
            if(config.mode==Engine.DARK||config.mode==Engine.COMBINED||config.mode==Engine.RULES){
                config.low=(int)number(low,0,10000,"ON threshold");
                config.high=(int)number(high,config.low+1,20000,"OFF threshold");
                config.enterDelay=(int)number(enter,1,300,"Dark delay");
                config.exitDelay=(int)number(exit,1,300,"Bright delay");
            }
            if(config.mode==Engine.BLINK){
                config.onSeconds=(int)number(onSeconds,1,3600,"Blink on duration");
                config.offSeconds=(int)number(offSeconds,1,3600,"Blink off duration");
            }
            if(config.mode==Engine.MOTION||config.mode==Engine.RULES)
                config.motionSeconds=(int)number(motionSeconds,1,3600,"Motion hold");
            if(config.mode==Engine.SHAKE)
                config.shakeSensitivity=(int)number(shakeThreshold,12,35,"Shake sensitivity");
            config.timerSeconds=number(timer,0,31536000,"Timer");
            config.minimumBattery=(int)number(battery,5,95,"Battery threshold");
            config.brightness=strength.getProgress()+1;config.keepAwake=awake.isChecked();config.resumeReminder=boot.isChecked();
            if(config.mode==Engine.COUNTDOWN&&config.timerSeconds==0)throw new IllegalArgumentException("Countdown needs a duration greater than zero");
            if((config.mode==Engine.SCHEDULE||config.mode==Engine.COMBINED)&&config.start==config.end)
                throw new IllegalArgumentException("Schedule start and end must differ");
            if(config.mode==Engine.RULES&&config.rules.isEmpty())throw new IllegalArgumentException("Add at least one custom rule");
            return true;
        }catch(IllegalArgumentException e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();return false;}
    }
    private void inspectHardware(){
        TorchHardware t=new TorchHardware(this);knownStrength=t.maxStrength;
        SensorManager sm=(SensorManager)getSystemService(SENSOR_SERVICE);
        boolean light=sm!=null&&sm.getDefaultSensor(Sensor.TYPE_LIGHT)!=null;
        boolean accel=sm!=null&&sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)!=null;
        hardwareLabel.setText((t.supports()?"Flash detected":"Flash not detected (camera permission may be needed)")+
            " · "+(knownStrength>1?knownStrength+" intensity levels":"Fixed-intensity hardware")+
            " · Light sensor "+(light?"available":"missing")+" · Motion sensor "+(accel?"available":"missing"));
        strength.setEnabled(knownStrength>1);
        strengthLabel.setText(knownStrength>1?"Intensity  •  "+(strength.getProgress()+1)+"%":"Intensity  •  Hardware controlled");
    }
    private void startClicked(){
        if(!collect())return;SettingsStore.save(this,config);
        if(config.mode==Engine.BLINK||config.mode==Engine.SOS){
            new AlertDialog.Builder(this).setTitle("Flashing light warning")
                .setMessage("Flashing lights can cause discomfort or seizures in sensitive people. Avoid using this near people, drivers or traffic.")
                .setPositiveButton("Start anyway",(d,w)->requestAndStart()).setNegativeButton("Cancel",null).show();
        }else requestAndStart();
    }
    private void requestAndStart(){
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
             && !SettingsStore.prefs(this).getBoolean("notificationAsked",false))){
            permissionFlow=true;
            if(Build.VERSION.SDK_INT>=33){
                SettingsStore.prefs(this).edit().putBoolean("notificationAsked",true).apply();
                requestPermissions(new String[]{Manifest.permission.CAMERA,Manifest.permission.POST_NOTIFICATIONS},REQUEST_PERMISSIONS);
            }else requestPermissions(new String[]{Manifest.permission.CAMERA},REQUEST_PERMISSIONS);
            return;
        }
        launch();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request!=REQUEST_PERMISSIONS||!permissionFlow)return;permissionFlow=false;
        if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED){inspectHardware();launch();}
        else new AlertDialog.Builder(this).setTitle("Camera permission required")
            .setMessage("Android uses the Camera permission for the flashlight. No pictures or videos are captured. Enable it in app settings if denied.")
            .setPositiveButton("Settings",(d,w)->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))))
            .setNegativeButton("Cancel",null).show();
    }
    private void launch(){
        try{
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(411);
            pendingStart=true;updateAction();
            Intent i=new Intent(this,LightService.class).setAction(LightService.START);
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
            handler.postDelayed(()->{pendingStart=false;renderStatus();},1400);
        }catch(RuntimeException e){
            pendingStart=false;updateAction();Toast.makeText(this,"Android could not start the service: "+e.getClass().getSimpleName(),Toast.LENGTH_LONG).show();
        }
    }
    private void stop(){
        pendingStart=false;
        try{startService(new Intent(this,LightService.class).setAction(LightService.STOP));}
        catch(RuntimeException e){stopService(new Intent(this,LightService.class));}
        updateAction();
    }
    private void renderStatus(){
        LightService.State s=LightService.state;
        String b=s.running?(s.lit?"LIGHT ON":"MONITORING"):"READY";
        badge.setText(b);badge.setTextColor(s.running?GREEN:MUTED);badge.setBackground(shape(s.running?0xff17382d:INSET,BORDER,24));
        status.setText(pendingStart&&!s.running?"Starting…":s.message);
        modeLive.setText(s.running?Engine.MODES[s.mode].toUpperCase(Locale.ROOT):"STANDBY");
        lamp.setAlpha(s.lit?1f:0.55f);
        lamp.setBackground(shape(s.lit?0xff59451d:INSET,s.lit?GOLD:BORDER,22));
        luxValue.setText(!s.running||Float.isNaN(s.lux)?"—":String.format(Locale.US,"%.1f lx",s.lux));
        int level=s.battery;
        if(level<0||!s.running){
            BatteryManager bm=(BatteryManager)getSystemService(BATTERY_SERVICE);
            if(bm!=null)level=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        }
        batteryValue.setText(level<0||level>100?"—":level+"%");
        remainingValue.setText(s.running&&s.remaining>=0?formatDuration(s.remaining)+" remaining":s.running?"Session active · no timer":"No active timer");
        updateAction();
    }
    private String formatDuration(long value){
        long d=value/86400,h=(value/3600)%24,m=(value/60)%60,s=value%60;
        return (d>0?d+"d ":"")+String.format(Locale.US,"%02d:%02d:%02d",h,m,s);
    }
    private void updateAction(){
        if(action==null)return;
        boolean active=LightService.state.running||pendingStart;
        String label=active?"Stop automation":config.mode==Engine.MANUAL?"Turn flashlight on":"Start automation";
        if(!label.contentEquals(action.getText())){
            action.setText(label);action.setTextColor(active?WHITE:BG);
            ripple(action,active?0xffa6313b:GOLD,0,14);
        }
    }
    @Override protected void onResume(){super.onResume();visible=true;handler.removeCallbacks(refresh);inspectHardware();handler.post(refresh);}
    @Override protected void onPause(){visible=false;handler.removeCallbacks(refresh);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
}
