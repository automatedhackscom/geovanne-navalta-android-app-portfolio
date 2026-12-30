package com.geo.geoflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.app.NotificationManager;
import android.service.notification.NotificationListenerService;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.io.InputStream;
import static com.geo.geoflow.Ui.*;

/** Premium native control center; no third-party SDK, account login or media upload server. */
public final class SocialActivity extends Activity {
    private static final int PICK_VIDEO=450, PICK_REPLY_TXT=452;
    private Ui ui;
    private SharedPreferences prefs;
    private LinearLayout content;
    private TextView live,selected,replyDiagnostics;
    private EditText template;
    private Spinner replySource;
    private TextView replyImportLabel;
    private long replyImportGeneration;
    private Uri video;
    private int tab=0;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable refresh=new Runnable(){
        @Override public void run(){
            updateLive();main.postDelayed(this,1000);
        }
    };
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);ui=new Ui(this);prefs=getSharedPreferences("geoflow.social.v2",MODE_PRIVATE);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        if(getIntent().getBooleanExtra("messenger",false))tab=2;
        if(saved!=null){tab=saved.getInt("tab",0);String temp=saved.getString("video");if(temp!=null)video=Uri.parse(temp);}
        if(video==null){
            String uri=prefs.getString("video","");
            if(!uri.isEmpty())video=Uri.parse(uri);
        }
        render();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("tab",tab);if(video!=null)out.putString("video",video.toString());super.onSaveInstanceState(out);
    }
    @Override protected void onResume(){super.onResume();main.removeCallbacks(refresh);main.post(refresh);}
    @Override protected void onPause(){main.removeCallbacks(refresh);super.onPause();}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void render(){
        live=selected=replyDiagnostics=null;template=null;replySource=null;replyImportLabel=null;
        LinearLayout page=ui.col();page.setBackgroundColor(INK);
        if(Build.VERSION.SDK_INT>=30)ui.inset(page);
        LinearLayout header=ui.row();ui.pad(header,18,12);
        View back=ui.symbol("BACK",TEXT);back.setContentDescription("Bumalik");
        ui.click(back,TILE,14,0,this::finish);header.addView(back,ui.dp(44),ui.dp(44));
        ui.grow(header,ui.txt("Social Automation",22,TEXT,true),12);
        ui.put(page,header,0);
        LinearLayout tabs=ui.row();ui.pad(tabs,18,3);
        String[] names={"Videos","Gallery","Messenger"};
        for(int i=0;i<names.length;i++){
            final int index=i;TextView t=ui.btn(names[i],tab==i?MINT:TILE,tab==i?DARK:TEXT,()->{tab=index;render();});
            t.setTextSize(13);ui.pad(t,5,10);ui.grow(tabs,t,i==0?0:5);
        }
        ui.put(page,tabs,0);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        content=ui.col();ui.pad(content,18,17);
        scroll.addView(content,new ScrollView.LayoutParams(MATCH,WRAP));
        page.addView(scroll,new LinearLayout.LayoutParams(MATCH,0,1));
        if(tab==0)videos();else if(tab==1)gallery();else messenger();
        FrameLayout frame=new FrameLayout(this);
        frame.addView(page,new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels,ui.dp(680)),MATCH,Gravity.CENTER_HORIZONTAL));
        setContentView(frame);updateLive();
    }
    private void hero(String label,String heading,String description){
        LinearLayout p=ui.panel();ui.put(p,ui.kicker(label,MINT),0);
        ui.put(p,ui.txt(heading,25,TEXT,true),8);
        ui.put(p,ui.txt(description,14,SUB,false),9);ui.put(content,p,0);
    }
    private Spinner spinner(String[] choices,int index){
        Spinner s=new Spinner(this);
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,choices);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);
        s.setSelection(Math.max(0,Math.min(index,choices.length-1)));
        ui.pad(s,12,10);s.setMinimumHeight(ui.dp(48));s.setBackground(ui.shape(TILE,13,LINE));
        return s;
    }
    private EditText number(LinearLayout p,String label,int value){
        ui.put(p,ui.txt(label,14,TEXT,true),13);
        EditText e=ui.field(label,Integer.toString(value),true,false);ui.put(p,e,5);return e;
    }
    private int intValue(EditText e){
        try{return Integer.parseInt(e.getText().toString());}
        catch(NumberFormatException ex){throw new IllegalArgumentException("Maglagay ng wastong numero.");}
    }
    private void videos(){
        hero("VIDEO SESSION","Reels at Shorts","Awtomatikong navigation sa suportadong feed, timed swipe at visible na Pause/Stop.");
        live=ui.txt("",14,MINT,true);ui.put(content,live,14);
        LinearLayout p=ui.panel();ui.put(p,ui.txt("Target video app",15,TEXT,true),0);
        Spinner app=spinner(new String[]{"Facebook Reels","Facebook Lite Reels","YouTube Shorts"},prefs.getInt("app",0));
        ui.put(p,app,8);
        EditText count=number(p,"Bilang ng video intervals (1–100)",prefs.getInt("count",10));
        EditText play=number(p,"Watch/play time bawat video (3–180 s)",prefs.getInt("play",15));
        EditText pause=number(p,"Video pause bago mag-next (0–120 s)",prefs.getInt("pause",0));
        EditText resume=number(p,"Play muli bago mag-swipe (1–60 s)",prefs.getInt("resume",5));
        ui.put(p,ui.txt("0 = swipe-only. Kung hindi makilala ang feed o Play/Pause controls, buksan ang tunay na Reels/Shorts feed at pindutin ang Swipe here sa floating bar. Ito ay swipe-only para sa session; walang automatic playback tap.",13,SUB,false),8);
        ui.put(p,ui.primary("Simulan ang video session",()->{
            try{
                int index=app.getSelectedItemPosition();
                String pkg=index==0?SocialPlan.FACEBOOK:index==1?SocialPlan.LITE:SocialPlan.YOUTUBE;
                SocialPlan plan=new SocialPlan(pkg,intValue(count),intValue(play),intValue(pause),intValue(resume));
                FlowService f=FlowService.instance;
                if(f==null){toast("I-enable muna ang GeoFlow Controls.");openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS);return;}
                if(f.occupied()){toast("May aktibong session. Pindutin muna ang Stop.");return;}
                if(Apps.launchIntent(this,Routine.Step.open(pkg,"",plan.name()))==null){toast("Hindi naka-install ang target app.");return;}
                new AlertDialog.Builder(this).setTitle("Simulan ang "+plan.name()+"?")
                        .setMessage(plan.videos+" video intervals • "+plan.playSeconds+" s watch • "+plan.pauseSeconds+" s pause • "+(plan.pauseSeconds>0?plan.resumeSeconds:0)+" s resume\n\nGamitin habang naka-unlock ang screen. Kung hindi nakilala ang layout, buksan ang tunay na Reels/Shorts screen at pindutin ang Swipe here para sa supervised swipe-only mode. Hindi nito gagawin ang configured video pause/resume. Hindi nito binibilang o ginagarantiya ang views.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Start",(d,w)->{
                            FlowService service=FlowService.instance;
                            if(service==null||service.occupied()){toast("Hindi na available ang session.");return;}
                            prefs.edit().putInt("app",index).putInt("count",plan.videos).putInt("play",plan.playSeconds).putInt("pause",plan.pauseSeconds).putInt("resume",plan.resumeSeconds).apply();
                            service.startSocial(plan);
                        }).show();
            }catch(IllegalArgumentException ex){toast(ex.getMessage());}
        }),18);
        ui.put(p,ui.alt("Accessibility settings",()->openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)),8);
        ui.put(content,p,13);
        ui.put(content,ui.txt("Kung hindi awtomatikong makita ang Reels/Shorts: buksan muna ang aktuwal na full-screen video, isara ang comments/dialog/keyboard, saka pindutin ang Swipe here sa floating bar. May karagdagang 120 s confirmation window pagkatapos ng 45 s automatic detection. Manatili sa feed; ang fallback ay swipe-only. Ang bilang ng intervals ay kasama ang unang video (10 intervals = hanggang 9 swipes).",14,SUB,false),14);
    }
    private void gallery(){
        hero("MEDIA PICKER","Video mula sa gallery","Pumili ng sariling video. Awtomatikong ipapasa sa suportadong composer; ikaw ang magre-review at mag-publish.");
        LinearLayout p=ui.panel();
        selected=ui.txt(video==null?"Wala pang napiling video":videoName(),16,TEXT,true);ui.put(p,selected,0);
        ui.put(p,ui.primary("Pumili ng video",()->{
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            try{startActivityForResult(pick,PICK_VIDEO);}catch(ActivityNotFoundException e){toast("Walang available na gallery/file picker.");}
        }),13);
        ui.put(p,ui.alt("Alisin ang selection",()->{clearVideo();selected.setText("Wala pang napiling video");}),8);
        ui.put(p,ui.txt("Destination",14,TEXT,true),16);
        Spinner target=spinner(new String[]{"Facebook","Facebook Lite","YouTube"},prefs.getInt("shareApp",0));ui.put(p,target,6);
        ui.put(p,ui.primary("Buksan ang upload composer",()->{
            int i=target.getSelectedItemPosition();
            String pkg=i==0?SocialPlan.FACEBOOK:i==1?SocialPlan.LITE:SocialPlan.YOUTUBE;
            prefs.edit().putInt("shareApp",i).apply();shareVideo(pkg);
        }),14);
        ui.put(content,p,14);
        ui.put(content,ui.txt("Hindi direktang nagpo-post ang GeoFlow. Ang target app ang magtatakda kung feed, Reel, Short o ibang upload composer ang available. Kapag hindi tumatanggap ng shared video ang app, mag-upload mula sa loob nito.",14,SUB,false),14);
    }
    private String videoName(){
        try(Cursor c=getContentResolver().query(video,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))return c.getString(0);
        }catch(RuntimeException ignored){}
        return "Napiling video";
    }
    private void clearVideo(){
        if(video!=null)try{getContentResolver().releasePersistableUriPermission(video,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(RuntimeException ignored){}
        video=null;prefs.edit().remove("video").apply();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK_REPLY_TXT){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)importReplyFile(data.getData());
            return;
        }
        if(request!=PICK_VIDEO||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri next=data.getData();
        try{
            String type=getContentResolver().getType(next);
            if(!"content".equals(next.getScheme())||type==null||!type.startsWith("video/")){toast("Pumili ng valid na video.");return;}
            try(android.os.ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(next,"r")){
                if(fd==null){toast("Hindi mabasa ang video.");return;}
            }
            if(!next.equals(video))clearVideo();
            video=next;
            try{
                getContentResolver().takePersistableUriPermission(video,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                prefs.edit().putString("video",video.toString()).apply();
            }catch(SecurityException ex){toast("Available ang video sa current session lamang.");}
            if(selected!=null)selected.setText(videoName());
        }catch(Exception ex){toast("Hindi mabasa ang napiling video.");}
    }
    private void shareVideo(String pkg){
        if(video==null){toast("Pumili muna ng video.");return;}
        try{
            String type=getContentResolver().getType(video);
            if(type==null||!type.startsWith("video/")){toast("Hindi na available ang video. Piliin muli.");return;}
            try(android.os.ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(video,"r")){
                if(fd==null)throw new IllegalStateException();
            }
            Intent share=new Intent(Intent.ACTION_SEND).setType(type).setPackage(pkg)
                    .putExtra(Intent.EXTRA_STREAM,video)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            share.setClipData(ClipData.newRawUri("Selected video",video));
            new AlertDialog.Builder(this).setTitle("Ipasa ang video?")
                    .setMessage(videoName()+"\n\nBubuksan ang napiling app. Suriin ang audience at caption bago i-publish.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Open composer",(d,w)->launchShare(share)).show();
        }catch(Exception ex){toast("Hindi na mabasa ang video. Piliin muli sa gallery.");}
    }
    private void launchShare(Intent intent){
        FlowService f=FlowService.instance;
        if(f!=null&&f.occupied()){toast("Itigil muna ang automation session.");return;}
        try{startActivity(intent);}
        catch(RuntimeException e){toast("Hindi sinusuportahan ng target app ang share intent o hindi ito naka-install.");}
    }
    private EditText messageField(String value){
        EditText e=new EditText(this);e.setTextColor(TEXT);e.setHintTextColor(SUB);
        e.setHint("Isulat ang message");e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setGravity(Gravity.TOP);e.setMinLines(3);e.setMaxLines(6);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});e.setText(value);
        e.setBackground(ui.shape(INK,13,LINE));ui.pad(e,12,10);return e;
    }
    private List<String> importedReplies(){
        String raw=prefs.getString("reply.txt","");
        if(raw.isEmpty())return Collections.emptyList();
        try{return ReplyTemplates.parse(raw);}catch(IllegalArgumentException e){return Collections.emptyList();}
    }
    private void updateReplyImportLabel(){
        if(replyImportLabel==null)return;
        int count=importedReplies().size();
        replyImportLabel.setText(count==0?"Wala pang TXT file":
                prefs.getString("reply.txt.name","Reply messages.txt")+" · "+count+" messages");
    }
    private void chooseReplyFile(){
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(pick,PICK_REPLY_TXT);}
        catch(ActivityNotFoundException e){toast("Walang available na TXT/file picker.");}
    }
    private String replyFileName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0)){
                String value=c.getString(0).replace('\n',' ').replace('\r',' ').trim();
                if(!value.isEmpty())return value.substring(0,Math.min(value.length(),120));
            }
        }catch(RuntimeException ignored){}
        return "Reply messages.txt";
    }
    private void importReplyFile(Uri uri){
        if(!"content".equals(uri.getScheme())){toast("Pumili ng TXT file gamit ang file picker.");return;}
        final long generation=++replyImportGeneration;
        if(replyImportLabel!=null)replyImportLabel.setText("Binabasa ang TXT file…");
        new Thread(()->{
            try(InputStream input=getContentResolver().openInputStream(uri)){
                List<String> values=ReplyTemplates.read(input);
                String filename=replyFileName(uri);
                main.post(()->{
                    if(isFinishing()||isDestroyed()||generation!=replyImportGeneration)return;
                    prefs.edit().putString("reply.txt",String.join("\n",values)).putString("reply.txt.name",filename)
                            .putInt("reply.source",1).apply();
                    if(replySource!=null)replySource.setSelection(1);
                    updateReplyImportLabel();
                    toast(values.size()+" messages imported. Pindutin ang Enable / Apply para gamitin.");
                });
            }catch(Exception ex){
                final String message=ex instanceof IllegalArgumentException||ex instanceof java.io.IOException?
                        ex.getMessage():null;
                main.post(()->{
                    if(isFinishing()||isDestroyed()||generation!=replyImportGeneration)return;
                    updateReplyImportLabel();
                    toast(message==null?"Hindi mabasa ang TXT file.":message);
                });
            }
        },"GeoFlow-TXT-import").start();
    }
    private void previewReplyFile(){
        List<String> values=importedReplies();
        if(values.isEmpty()){toast("Pumili muna ng TXT file.");return;}
        String[] rows=new String[values.size()];
        for(int i=0;i<rows.length;i++){
            String text=values.get(i);
            rows[i]=(i+1)+". "+(text.length()>100?text.substring(0,100)+"…":text);
        }
        new AlertDialog.Builder(this).setTitle("TXT preview · "+rows.length+" messages")
                .setItems(rows,(d,i)->new AlertDialog.Builder(this).setTitle("Message "+(i+1))
                        .setMessage(values.get(i)).setPositiveButton("Close",null).show())
                .setNegativeButton("Close",null).show();
    }
    private void clearReplyFile(){
        replyImportGeneration++;
        prefs.edit().remove("reply.txt").remove("reply.txt.name").putInt("reply.source",0).apply();
        if(replySource!=null)replySource.setSelection(0);
        updateReplyImportLabel();
        toast("Tinanggal ang TXT list. Apply o Turn off para baguhin ang active session.");
    }
    private void messenger(){
        hero("MESSENGER","Quick reply at auto-reply","Gumamit ng suportadong direct-reply notification. Hindi kailangang buksan ang bawat chat.");
        live=ui.txt("",14,MINT,true);ui.put(content,live,14);
        LinearLayout diagnostic=ui.panel();
        ui.put(diagnostic,ui.txt("Messenger diagnostics",18,TEXT,true),0);
        replyDiagnostics=ui.txt("",13,SUB,false);ui.put(diagnostic,replyDiagnostics,8);
        ui.put(diagnostic,ui.alt("Scan active notifications (no send)",()->{
            MessengerReplies m=MessengerReplies.instance;
            String report=m==null?listenerState():m.inspectActive();
            new AlertDialog.Builder(this).setTitle("Notification diagnostics").setMessage(report)
                    .setNegativeButton("Close",null).setPositiveButton("Copy report",(d,w)->{
                        ClipboardManager clipboard=getSystemService(ClipboardManager.class);
                        if(clipboard!=null){
                            clipboard.setPrimaryClip(ClipData.newPlainText("GeoFlow diagnostics",report));
                            toast("Diagnostic report copied.");
                        }
                    }).show();
        }),9);
        ui.put(diagnostic,ui.alt("Reconnect listener",()->{
            if(!listenerGranted()){openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);return;}
            if(MessengerReplies.instance!=null){toast("Notification listener is already connected.");return;}
            try{
                NotificationListenerService.requestRebind(new ComponentName(this,MessengerReplies.class));
                toast("Reconnect requested. Kapag connected na, Enable / Apply ulit.");
            }catch(RuntimeException ex){toast("Reconnect failed. I-toggle ang Notification access.");}
        }),7);
        ui.put(content,diagnostic,12);
        LinearLayout p=ui.panel();
        ui.put(p,ui.alt("Notification access settings",()->openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)),0);
        ui.put(p,ui.txt("Reply message source",14,TEXT,true),15);
        replySource=spinner(new String[]{"Single message","TXT messages · rotate"},importedReplies().isEmpty()?0:prefs.getInt("reply.source",0));
        ui.put(p,replySource,6);
        ui.put(p,ui.txt("Auto-reply message",14,TEXT,true),12);
        template=messageField(prefs.getString("reply","Kumusta! Salamat sa message. Babalikan kita sa lalong madaling panahon."));
        ui.put(p,template,6);
        replySource.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int position,long id){
                if(template!=null)template.setEnabled(position==0);
            }
            @Override public void onNothingSelected(AdapterView<?> parent){}
        });
        LinearLayout fileBox=ui.panel();
        ui.put(fileBox,ui.txt("TXT auto-reply list",17,TEXT,true),0);
        replyImportLabel=ui.txt("",13,MINT,true);ui.put(fileBox,replyImportLabel,6);updateReplyImportLabel();
        ui.put(fileBox,ui.alt("Upload TXT file",this::chooseReplyFile),10);
        LinearLayout fileActions=ui.row();
        ui.grow(fileActions,ui.alt("Preview",this::previewReplyFile),0);
        ui.grow(fileActions,ui.alt("Remove",this::clearReplyFile),6);
        ui.put(fileBox,fileActions,7);
        ui.put(fileBox,ui.txt("UTF-8 TXT: isang message bawat linya. Blank lines ignored. Hanggang 500 messages / 500 characters bawat message / 256 KB. Isa lang sa bawat bagong eligible reply, sunod-sunod at uulit sa simula.",13,SUB,false),8);
        ui.put(p,fileBox,12);
        EditText cooldown=number(p,"Reply ulit sa parehong chat pagkatapos (minuto, 1+)",prefs.getInt("reply.cooldown",10));
        CheckBox unlimited=new CheckBox(this);
        unlimited.setText("Until I turn it off");unlimited.setTextColor(TEXT);
        unlimited.setChecked(prefs.getBoolean("reply.unlimited",true));ui.put(p,unlimited,9);
        EditText minutes=number(p,"Optional session duration (minuto, 1+)",prefs.getInt("minutes",30));
        minutes.setEnabled(!unlimited.isChecked());
        unlimited.setOnCheckedChangeListener((v,checked)->minutes.setEnabled(!checked));
        CheckBox basic=new CheckBox(this);
        basic.setText("Basic notification compatibility");basic.setTextColor(TEXT);
        basic.setChecked(prefs.getBoolean("reply.basic",false));ui.put(p,basic,10);
        ui.put(p,ui.txt("I-enable lamang kung Basic notification ang nakalagay sa Diagnostics. Kapag kulang ang sender/group metadata, maaaring hindi matukoy ang group chat. Known groups at reply history ay bina-block pa rin.",13,SUB,false),3);
        ui.put(p,ui.txt("Bagong incoming Messenger notification lamang (one-to-one kapag may sapat na metadata). Ang cooldown ay kada chat; may minimum 1 minuto rin sa pagitan ng automatic replies sa lahat ng chat. Walang scheduled follow-up, duplicate, o reply sa lumang message. Apply para magamit ang bagong settings.",13,SUB,false),9);
        ui.put(p,ui.primary("I-enable / Apply auto-reply",()->{
            if(Build.VERSION.SDK_INT<30){toast("Android 11 o mas bago ang kailangan.");return;}
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    !=android.content.pm.PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},451);
                toast("Payagan ang status notification, saka pindutin muli ang Enable.");return;
            }
            android.app.NotificationManager manager=getSystemService(android.app.NotificationManager.class);
            if(manager==null||!manager.areNotificationsEnabled()){toast("I-enable ang GeoFlow notifications sa Android Settings.");return;}
            MessengerReplies service=MessengerReplies.instance;
            if(service==null){toast("I-enable muna ang Notification access.");return;}
            String msg=template.getText().toString().trim();
            try{
                final boolean noExpiry=unlimited.isChecked(), allowBasic=basic.isChecked();
                final int duration=noExpiry?0:intValue(minutes), interval=intValue(cooldown);
                final int source=replySource.getSelectedItemPosition();
                if(interval<1||(!noExpiry&&duration<1)){toast("Minimum 1 minuto ang cooldown at timed duration.");return;}
                List<String> values=source==1?importedReplies():Collections.singletonList(msg);
                final List<String> snapshot=new ReplyTemplates(values).messages();
                String first=snapshot.get(0);
                new AlertDialog.Builder(this).setTitle("Auto-reply sa incoming messages?")
                        .setMessage((noExpiry?"Active hanggang i-turn off mo.":"Session: "+duration+" minuto.")+
                                "\nCooldown bawat chat: "+interval+" minuto.\nSource: "+(source==1?snapshot.size()+" TXT messages (rotation)":"Single message")+
                                (allowBasic?"\nBasic compatibility ON: hindi laging makikilala ang group/outgoing metadata.":"")+
                                "\n\nUnang reply:\n"+first+"\n\nBagong suportadong incoming notification lang; hindi magse-send nang kusa kada timer. May 1-minutong global minimum. Pindutin ang Turn off anumang oras.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Enable / Apply",(d,w)->{
                            MessengerReplies current=MessengerReplies.instance;
                            if(current==null||!current.enable(snapshot,duration,interval,allowBasic)){toast("Hindi available ang notification listener o naka-block ang status notification.");return;}
                            SharedPreferences.Editor settings=prefs.edit().putInt("reply.source",source).putInt("reply.cooldown",interval)
                                    .putBoolean("reply.unlimited",noExpiry).putBoolean("reply.basic",allowBasic);
                            if(ReplyPolicy.validTemplate(msg))settings.putString("reply",msg);
                            if(!noExpiry)settings.putInt("minutes",duration);
                            settings.apply();updateLive();
                        }).show();
            }catch(IllegalArgumentException ex){toast(ex.getMessage());}
        }),15);
        ui.put(p,ui.btn("Turn off auto-reply",0xff502831,RED,()->{
            if(MessengerReplies.instance!=null)MessengerReplies.instance.disable("Auto-reply off.");updateLive();
        }),8);
        ui.put(content,p,14);
        LinearLayout manual=ui.panel();ui.put(manual,ui.txt("Manual send",18,TEXT,true),0);
        ui.put(manual,ui.alt("Reply sa napiling notification",this::pickReply),10);
        ui.put(manual,ui.alt("Bagong message sa Messenger",()->{
            EditText draft=messageField("");
            new AlertDialog.Builder(this).setTitle("Bagong message").setView(draft).setNegativeButton("Cancel",null)
                    .setPositiveButton("Open Messenger",(d,w)->{
                        String msg=draft.getText().toString().trim();
                        if(!ReplyPolicy.validTemplate(msg)){toast("Maglagay ng message.");return;}
                        launchShare(new Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(SocialPlan.MESSENGER).putExtra(Intent.EXTRA_TEXT,msg));
                    }).show();
        }),8);
        ui.put(manual,ui.txt("Piliin ang recipient at i-confirm ang send sa Messenger composer. Ang direct reply action ay hindi delivery receipt.",13,SUB,false),8);
        ui.put(content,manual,14);
        ui.put(content,ui.txt("Walang SMS, contacts, screenshot, stored incoming message bodies, o internet permission. Local lang ang Messenger metadata at diagnostics; walang chat content, sender name o thread IDs sa logs.",13,SUB,false),14);
    }
    private void pickReply(){
        MessengerReplies service=MessengerReplies.instance;
        if(service==null){toast("I-enable muna ang Notification access.");return;}
        ArrayList<MessengerReplies.Candidate> list=service.candidates();
        if(list.isEmpty()){toast("Walang bagong suportadong reply notification.");return;}
        String[] labels=new String[list.size()];
        for(int i=0;i<labels.length;i++)labels[i]=list.get(i).title+" · "+Math.max(0,(System.currentTimeMillis()-list.get(i).time)/1000)+" s ago";
        new AlertDialog.Builder(this).setTitle("Pumili ng chat notification").setItems(labels,(d,i)->{
            MessengerReplies.Candidate c=list.get(i);
            EditText e=messageField("");
            new AlertDialog.Builder(this).setTitle("Reply kay "+c.title).setView(e).setNegativeButton("Cancel",null)
                    .setPositiveButton("Send reply",(dialog,which)->{
                        MessengerReplies current=MessengerReplies.instance;
                        if(current==null||!current.manual(c,e.getText().toString()))
                            toast("Hindi ipinadala: maaaring expired, duplicate, limit o unavailable.");
                        else toast("Reply action sent sa Messenger.");
                        updateLive();
                    }).show();
        }).setNegativeButton("Cancel",null).show();
    }
    private void updateLive(){
        if(live==null)return;
        if(tab==0){
            FlowService f=FlowService.instance;
            String last=new Store(this).socialStatus();
            live.setText((f==null?"○ Accessibility off":f.occupied()?"● May aktibong session":"● Accessibility ready")+
                    (last.isEmpty()?"":"\nHuling video session: "+last));
        }else if(tab==2){
            MessengerReplies m=MessengerReplies.instance;
            live.setText(Build.VERSION.SDK_INT<30?"Android 11+ required":m==null?listenerState():
                    (m.enabled()?"● Auto-reply on · "+m.sessionLabel()+"\n":"○ Auto-reply off\n")+m.status());
            if(replyDiagnostics!=null)replyDiagnostics.setText(m==null?listenerState():m.diagnostics());
        }
    }
    private boolean listenerGranted(){
        if(Build.VERSION.SDK_INT<27)return false;
        NotificationManager manager=getSystemService(NotificationManager.class);
        return manager!=null&&manager.isNotificationListenerAccessGranted(new ComponentName(this,MessengerReplies.class));
    }
    private String listenerState(){
        return listenerGranted()?"○ Notification access granted · listener disconnected":"○ Notification access not granted";
    }
    private void openSettings(String action){
        try{startActivity(new Intent(action));}
        catch(RuntimeException e){toast("Buksan ang Android Settings nang mano-mano.");}
    }
}
