package com.geo.autocaller;

import android.Manifest;
import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.ContactsContract;
import android.telecom.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private final CallEngine e=CallEngine.I;
    private final ArrayList<CallEngine.Contact> selected=new ArrayList<>();
    private final ArrayList<CallEngine.Contact> imported=new ArrayList<>();
    private static final int TXT_REQUEST=13;
    private static final int LIMIT=CallEngine.MAX_SESSION;
    private boolean importing, loadingContacts;
    private TextView importStatus;
    private EditText batchStart;
    private Button importButton, batchButton, clearImportButton, clearSelectionButton;
    private int invalidRows, duplicateRows;
    private String importError="";
    private String importName="";
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Runnable observer=this::render;
    private LinearLayout root, callPanel, callControls;
    private TextView roleText, selectionText, status, countdown, callTitle, logText;
    private EditText timeout, manual;
    private Switch backgroundMode;
    private ProgressBar sessionProgress, timerProgress;
    private TextView progressLabel, modeLabel;
    private Button start, stop, choose, roleButton, manualCall, cancelQueue;
    private Call displayed; private int displayedState=-1;
    private boolean displayedMuted, displayedSpeaker, lockWindow, wakeWindow;
    private static final int TEAL=0xffE7C889, INK=0xffF6F3EB, MUTED=0xffB9B6AD, RED=0xffB64150;
    private static final int BASE=0xff101113, PANEL=0xff1A1C20, LINE=0xff34332F, SECONDARY=0xff2C3035;
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved); e.init(this); makeUi(); e.observer=observer; handleIntent(getIntent()); render();
    }
    @Override protected void onNewIntent(Intent i) {super.onNewIntent(i);setIntent(i);handleIntent(i);render();}
    private void handleIntent(Intent i) {
        if(Intent.ACTION_DIAL.equals(i.getAction()) && i.getData()!=null && "tel".equals(i.getData().getScheme())) manual.setText(i.getData().getSchemeSpecificPart());
    }
    @Override protected void onResume(){super.onResume(); e.observer=observer;e.foreground(true);render();}
    @Override protected void onPause(){if(e.observer==observer)e.observer=null;e.foreground(false);super.onPause();}
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus && root!=null)render();}
    @Override protected void onDestroy(){if(e.observer==observer)e.observer=null;io.shutdownNow();super.onDestroy();}
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private GradientDrawable bordered(int color,int radius,int stroke){GradientDrawable g=bg(color,radius);g.setStroke(dp(1),stroke);return g;}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));t.setLineSpacing(dp(2),1f);return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout card(String title){
        LinearLayout l=column();l.setPadding(dp(18),dp(15),dp(18),dp(16));l.setBackground(bordered(PANEL,22,LINE));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(14));root.addView(l,p);
        if(!title.isEmpty()){TextView t=text(title,18,INK);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));l.addView(t);}return l;
    }
    private Button button(LinearLayout parent,String label,int color,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(14);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        boolean gold=color==TEAL;int actual=color==MUTED?SECONDARY:color;int fg=gold?0xff17130D:INK;
        android.content.res.ColorStateList colors=new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xff777A7E,fg});b.setTextColor(colors);
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},bordered(0xff222428,13,LINE));states.addState(new int[]{},bordered(actual,13,gold?0xffE7C889:(color==RED?RED:LINE)));
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(gold?0x33101010:0x33FFFFFF),states,bg(Color.WHITE,13)));
        b.setMinHeight(dp(48));b.setPadding(dp(12),dp(10),dp(12),dp(10));b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);parent.addView(b,lp);return b;
    }
    private EditText edit(LinearLayout p,String hint,int type){EditText t=new EditText(this);t.setHint(hint);t.setTextColor(INK);t.setHintTextColor(MUTED);t.setSingleLine(true);t.setInputType(type);t.setBackground(bordered(BASE,13,LINE));t.setPadding(dp(14),dp(12),dp(14),dp(12));t.setMinHeight(dp(48));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);lp.bottomMargin=dp(5);p.addView(t,lp);return t;}
    private ProgressBar progress(LinearLayout parent,int max){ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(max);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(TEAL));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff36373A));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(8));lp.topMargin=dp(7);lp.bottomMargin=dp(8);parent.addView(bar,lp);return bar;}
    private void makeUi(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BASE);scroll.setClipToPadding(false);root=column();root.setPadding(dp(18),dp(16),dp(18),dp(24));scroll.addView(root);setContentView(scroll);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(18)+a.left,dp(16)+a.top,dp(18)+a.right,dp(24)+a.bottom);return insets;});
        root.setFocusableInTouchMode(true);root.requestFocus();
        TextView kicker=text("G E O   /   E D I T I O N   0 3",11,TEAL);kicker.setTypeface(Typeface.create("sans-serif-medium",0));root.addView(kicker);
        TextView heading=text("Auto Caller",36,INK);heading.setTypeface(Typeface.create("sans-serif-light",0));root.addView(heading);
        TextView subtitle=text("Private cellular workspace  •  v1.3.0",13,MUTED);subtitle.setPadding(0,0,0,dp(19));root.addView(subtitle);
        callPanel=card("Live call");callTitle=text("",23,INK);callPanel.addView(callTitle);callControls=column();callPanel.addView(callControls);
        LinearLayout run=card("Session overview");run.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff242321,PANEL,BASE}));GradientDrawable hero=(GradientDrawable)run.getBackground();hero.setCornerRadius(dp(24));hero.setStroke(dp(1),0xff65583F);
        modeLabel=text("STANDBY",12,TEAL);modeLabel.setLetterSpacing(.12f);run.addView(modeLabel);
        countdown=text("—",42,TEAL);countdown.setTypeface(Typeface.create("sans-serif-light",0));run.addView(countdown);timerProgress=progress(run,120);
        status=text("Ready",16,INK);run.addView(status);progressLabel=text("0 / 0 attempted",13,MUTED);run.addView(progressLabel);sessionProgress=progress(run,LIMIT);
        start=button(run,"Start selected calls",TEAL,this::startSession);cancelQueue=button(run,"Cancel automation · keep call",MUTED,()->e.stop("Automation cancelled; current call left untouched"));stop=button(run,"Stop & end automated call",RED,e::stopAndEnd);
        LinearLayout access=card("01  /  Phone access");roleText=text("",14,MUTED);access.addView(roleText);roleButton=button(access,"Set as default Phone app",TEAL,this::requestRole);button(access,"Grant call & notification access",MUTED,this::requestCallPermissions);
        LinearLayout contacts=card("02  /  Contact queue");contacts.addView(text("Select up to "+LIMIT+" unique saved numbers. One attempt per number. Choose only contacts expecting your call.",14,MUTED));selectionText=text("No contacts selected",15,INK);contacts.addView(selectionText);choose=button(contacts,"Choose contacts (up to "+LIMIT+")",TEAL,this::pickContacts);clearSelectionButton=button(contacts,"Clear selection",MUTED,()->{if(!e.busy()){selected.clear();render();}});
        LinearLayout file=card("03  /  Import numbers");file.addView(text("TXT • one number per line, comma or semicolon. No fixed import limit; review up to 100 per session.",14,MUTED));importStatus=text("No TXT imported",14,INK);file.addView(importStatus);importButton=button(file,"Import TXT file",TEAL,this::chooseTxt);
        batchStart=edit(file,"Starting row (1-based)",InputType.TYPE_CLASS_NUMBER);batchStart.setText("1");batchButton=button(file,"Review TXT batch",MUTED,this::reviewBatch);clearImportButton=button(file,"Clear imported list",MUTED,()->{if(!e.busy()&&!importing){imported.clear();importName="";importError="";invalidRows=duplicateRows=0;batchStart.setText("1");render();}});
        LinearLayout config=card("04  /  Session preferences");config.addView(text("No-answer timeout • seconds (5–120). Speakerphone is requested automatically when dialing.",14,MUTED));timeout=edit(config,"20",InputType.TYPE_CLASS_NUMBER);timeout.setText(String.valueOf(getPreferences(0).getInt("timeout",20)));
        backgroundMode=new Switch(this);backgroundMode.setText("Continue with screen locked");backgroundMode.setTextColor(INK);backgroundMode.setPadding(0,dp(12),0,dp(8));backgroundMode.setMinHeight(dp(48));backgroundMode.setChecked(getPreferences(0).getBoolean("background",true));config.addView(backgroundMode);backgroundMode.setOnCheckedChangeListener((v,on)->getPreferences(0).edit().putBoolean("background",on).apply());
        config.addView(text("When enabled, the confirmed queue can continue with a persistent notification while the screen is off. After a timeout, wait 5 seconds before the next number. Answered or manually ended calls stop the queue.",13,MUTED));
        LinearLayout dial=card("05  /  Manual dialer");manual=edit(dial,"Phone number",InputType.TYPE_CLASS_PHONE);manualCall=button(dial,"Call now · no timer",TEAL,this::manualDial);
        LinearLayout history=card("06  /  Session activity");logText=text("No activity",13,MUTED);history.addView(logText);
        root.addView(text("Local workspace • no audio recording • no automatic restart. Carrier charges may apply.",12,MUTED));
    }
    private boolean granted(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    private void requestRole(){RoleManager rm=getSystemService(RoleManager.class);if(rm.isRoleAvailable(RoleManager.ROLE_DIALER)&&!e.hasRole())startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER),10);else render();}
    private void requestCallPermissions(){ArrayList<String> p=new ArrayList<>();if(!granted(Manifest.permission.CALL_PHONE))p.add(Manifest.permission.CALL_PHONE);if(!granted(Manifest.permission.READ_PHONE_STATE))p.add(Manifest.permission.READ_PHONE_STATE);if(Build.VERSION.SDK_INT>=33&&!granted(Manifest.permission.POST_NOTIFICATIONS))p.add(Manifest.permission.POST_NOTIFICATIONS);if(!p.isEmpty())requestPermissions(p.toArray(new String[0]),11);else render();}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==12&&granted(Manifest.permission.READ_CONTACTS))pickContacts();render();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);render();if(request==10&&e.hasRole())requestCallPermissions();if(request==TXT_REQUEST&&result==RESULT_OK&&data!=null&&data.getData()!=null)loadTxt(data.getData());}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void pickContacts(){
        if(e.busy()||importing||loadingContacts)return;
        if(!granted(Manifest.permission.READ_CONTACTS)){requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},12);return;}
        loadingContacts=true;render();
        io.execute(()->{
            ArrayList<CallEngine.Contact> all=new ArrayList<>();String err=null;
            try(Cursor c=getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,ContactsContract.CommonDataKinds.Phone.NUMBER},null,null,ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME+" COLLATE NOCASE ASC")){
                Set<String> seen=new HashSet<>();if(c!=null)while(c.moveToNext()) {String n=c.getString(0),p=c.getString(1);if(p!=null&&e.validNumber(p)&&seen.add(android.telephony.PhoneNumberUtils.normalizeNumber(p)))all.add(new CallEngine.Contact(n==null?"Unknown":n,p));}
            }catch(RuntimeException ex){err=ex.getClass().getSimpleName();}
            String failure=err;runOnUiThread(()->{if(isFinishing()||isDestroyed())return;loadingContacts=false;render();if(failure!=null)toast("Contacts unavailable: "+failure);else showPicker(all);});
        });
    }
    private void showPicker(ArrayList<CallEngine.Contact> all){
        LinkedHashMap<String,CallEngine.Contact> picked=new LinkedHashMap<>();Set<String> available=new HashSet<>();for(CallEngine.Contact c:all)available.add(key(c));for(CallEngine.Contact c:selected)if(available.contains(key(c)))picked.put(key(c),c);
        LinearLayout panel=column();panel.setPadding(dp(16),0,dp(16),0);EditText query=edit(panel,"Search name or number",InputType.TYPE_CLASS_TEXT);TextView count=text("",14,MUTED);panel.addView(count);
        ListView list=new ListView(this);list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);panel.addView(list,new LinearLayout.LayoutParams(-1,dp(350)));
        ArrayList<CallEngine.Contact> filtered=new ArrayList<>();ArrayAdapter<CallEngine.Contact> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_multiple_choice,filtered);list.setAdapter(adapter);
        Runnable refresh=()->{String q=query.getText().toString().toLowerCase(Locale.ROOT);filtered.clear();for(CallEngine.Contact c:all)if(c.toString().toLowerCase(Locale.ROOT).contains(q))filtered.add(c);adapter.notifyDataSetChanged();list.clearChoices();for(int j=0;j<filtered.size();j++)list.setItemChecked(j,picked.containsKey(key(filtered.get(j))));count.setText(picked.size()+" selected (maximum "+LIMIT+")");};
        query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){refresh.run();}public void afterTextChanged(Editable a){}});
        list.setOnItemClickListener((p,v,position,id)->{CallEngine.Contact c=filtered.get(position);String k=key(c);if(picked.containsKey(k))picked.remove(k);else if(picked.size()<LIMIT)picked.put(k,c);else toast("Maximum "+LIMIT+" contacts per session");list.setItemChecked(position,picked.containsKey(k));count.setText(picked.size()+" selected (maximum "+LIMIT+")");});
        button(panel,"Select visible (up to "+LIMIT+")",TEAL,()->{for(CallEngine.Contact c:filtered){if(picked.size()>=LIMIT)break;picked.put(key(c),c);}refresh.run();});
        button(panel,"Clear checked numbers",MUTED,()->{picked.clear();refresh.run();});refresh.run();
        new AlertDialog.Builder(this).setTitle("Select up to "+LIMIT+" saved numbers").setView(panel).setNegativeButton("Cancel",null).setPositiveButton("Use selection",(d,w)->{selected.clear();selected.addAll(picked.values());render();}).show();
    }
    private void chooseTxt(){
        if(e.busy()||importing||loadingContacts)return;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain");
        try{startActivityForResult(intent,TXT_REQUEST);}catch(ActivityNotFoundException ex){toast("No document picker available");}
    }
    private void loadTxt(Uri uri){
        if(e.busy()||importing||loadingContacts)return;
        importing=true;importError="";render();
        io.execute(()->{
            LinkedHashMap<String,CallEngine.Contact> parsed=new LinkedHashMap<>();
            int invalid=0,duplicates=0;String failure=null;String name="TXT file";
            try(Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
                if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
            }catch(RuntimeException ignored){}
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("File unavailable");
                try(BufferedReader reader=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
                    String line;
                    while((line=reader.readLine())!=null){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Import cancelled");
                        for(String entry:line.split("[,;]")){
                            String number=entry.replace("\uFEFF", "").trim();
                            if(number.isEmpty())continue;
                            if(!e.validNumber(number)){invalid++;continue;}
                            String normalized=android.telephony.PhoneNumberUtils.normalizeNumber(number);
                            if(parsed.containsKey(normalized)){duplicates++;continue;}
                            parsed.put(normalized,new CallEngine.Contact("TXT #"+(parsed.size()+1),normalized));
                        }
                    }
                }
            }catch(IOException|RuntimeException ex){failure=ex.getClass().getSimpleName()+": "+String.valueOf(ex.getMessage());}
            final int bad=invalid,dup=duplicates;final String error=failure,fileName=name;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                importing=false;
                if(error!=null){importError="Import failed: "+error;toast(importError);}
                else if(parsed.isEmpty()){importError="No valid numbers. Invalid: "+bad+"; duplicates: "+dup;toast(importError);}
                else{imported.clear();imported.addAll(parsed.values());invalidRows=bad;duplicateRows=dup;importName=fileName;importError="";batchStart.setText("1");toast(imported.size()+" unique numbers imported");}
                render();
            });
        });
    }
    private void reviewBatch(){
        if(e.busy()||importing||imported.isEmpty())return;
        int from;
        try{from=Integer.parseInt(batchStart.getText().toString().trim());}catch(NumberFormatException ex){toast("Enter a valid starting row");return;}
        if(from<1||from>imported.size()){toast("Starting row must be 1–"+imported.size());return;}
        final int first=from-1,last=first+Math.min(LIMIT,imported.size()-first);
        ArrayList<CallEngine.Contact> batch=new ArrayList<>(imported.subList(first,last));
        String[] labels=new String[batch.size()];boolean[] checked=new boolean[batch.size()];
        Arrays.fill(checked,true);for(int i=0;i<batch.size();i++)labels[i]=batch.get(i).toString();
        new AlertDialog.Builder(this).setTitle("Review TXT rows "+from+"–"+last)
            .setMultiChoiceItems(labels,checked,(d,which,on)->checked[which]=on)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Use selection",(d,w)->{
                if(e.busy())return;selected.clear();for(int i=0;i<batch.size();i++)if(checked[i])selected.add(batch.get(i));
                render();toast(selected.size()+" selected. Tap Start to confirm calls.");
            }).show();
    }
    private String key(CallEngine.Contact c){return android.telephony.PhoneNumberUtils.normalizeNumber(c.number);}
    private void startSession(){
        if(!e.hasRole()){requestRole();return;}if(!granted(Manifest.permission.CALL_PHONE)||!granted(Manifest.permission.READ_PHONE_STATE)||(Build.VERSION.SDK_INT>=33&&!granted(Manifest.permission.POST_NOTIFICATIONS))){requestCallPermissions();return;}
        if(e.busy())return;
        if(selected.isEmpty()){toast("Select at least one contact or imported number");return;}if(selected.size()>LIMIT){toast("Select no more than "+LIMIT+" numbers");return;}int t;try{t=Integer.parseInt(timeout.getText().toString());}catch(NumberFormatException ex){toast("Enter 5–120 seconds");return;}if(t<5||t>120){toast("Enter 5–120 seconds");return;}
        getPreferences(0).edit().putInt("timeout",t).apply();final int value=t;final boolean background=backgroundMode.isChecked();new AlertDialog.Builder(this).setTitle("Start automatic calling?").setMessage("Call "+selected.size()+" selected number(s), one attempt per number. Timeout: "+t+" seconds. "+(background?"This session can continue when the screen is locked; use the notification to stop it. ":"New calls stop when the app is hidden. ")+"Confirm that the contacts expect these calls.").setNegativeButton("Cancel",null).setPositiveButton("Start",(d,w)->SessionService.launch(this,new ArrayList<>(selected),value,background)).show();
    }
    private void manualDial(){
        if(!e.hasRole()){requestRole();return;}if(!granted(Manifest.permission.CALL_PHONE)){requestCallPermissions();return;}String n=manual.getText().toString().trim();if(n.isEmpty()){toast("Enter a phone number");return;}if(e.busy()||!e.calls.isEmpty()){toast("Finish the current call first");return;}
        try{getSystemService(TelecomManager.class).placeCall(Uri.fromParts("tel",n,null),CallEngine.speakerExtras());}catch(RuntimeException ex){toast("Could not place call: "+ex.getClass().getSimpleName());}
    }
    private void lockUi(Call c){
        int requested=getIntent()==null?-1:getIntent().getIntExtra("call_id",-1);
        boolean callWindow=c!=null && e.byId(requested)==c;
        boolean wakeScreen=callWindow && c.getState()==Call.STATE_RINGING;
        if(callWindow!=lockWindow){lockWindow=callWindow;setShowWhenLocked(callWindow);}
        if(wakeScreen!=wakeWindow){wakeWindow=wakeScreen;setTurnScreenOn(wakeScreen);}
        boolean restricted=callWindow && getSystemService(KeyguardManager.class).isKeyguardLocked();
        for(int i=0;i<root.getChildCount();i++){View v=root.getChildAt(i);if(v!=callPanel)v.setVisibility(restricted?View.GONE:View.VISIBLE);}
    }
    private void render(){
        if(status==null||isDestroyed())return;boolean has=e.hasRole();roleText.setText(has?"Default Phone app: enabled":"Default Phone app: not enabled");roleButton.setEnabled(!has);selectionText.setText(selected.isEmpty()?"No numbers selected":selected.size()+" / "+LIMIT+" selected\n"+android.text.TextUtils.join("\n",selected.subList(0,Math.min(10,selected.size())))+(selected.size()>10?"\n… and "+(selected.size()-10)+" more":""));
        importStatus.setText(importing?"Reading TXT…":(imported.isEmpty()?"No TXT imported":importName+"\n"+imported.size()+" unique numbers • "+duplicateRows+" duplicates skipped • "+invalidRows+" invalid skipped")+(importError.isEmpty()?"":"\n"+importError));
        importButton.setEnabled(!e.busy()&&!importing&&!loadingContacts);batchButton.setEnabled(!e.busy()&&!importing&&!loadingContacts&&!imported.isEmpty());clearImportButton.setEnabled(!e.busy()&&!importing&&!loadingContacts&&!imported.isEmpty());batchStart.setEnabled(!e.busy()&&!importing&&!loadingContacts);clearSelectionButton.setEnabled(!e.busy()&&!importing&&!loadingContacts);status.setText(e.status);
        countdown.setText(e.deadline>0?String.format(Locale.ROOT,"%02d s",e.remaining()):"—");timerProgress.setMax(Math.max(1,e.seconds));timerProgress.setProgress((int)e.remaining());
        modeLabel.setText(e.launching?"PREPARING":e.running?(e.answered?"CONNECTED":(e.backgroundEnabled?"ACTIVE • BACKGROUND ENABLED":"ACTIVE • FOREGROUND ONLY")):"STANDBY");
        progressLabel.setText(e.attempted+" / "+e.total+" attempted");sessionProgress.setMax(Math.max(1,e.total));sessionProgress.setProgress(e.attempted);
        start.setEnabled(!e.busy()&&e.calls.isEmpty()&&!importing&&!loadingContacts);choose.setEnabled(!e.busy()&&!importing&&!loadingContacts);timeout.setEnabled(!e.busy());backgroundMode.setEnabled(!e.busy());stop.setEnabled(e.running);cancelQueue.setEnabled(e.running);manualCall.setEnabled(!e.busy()&&e.calls.isEmpty());logText.setText(e.log.isEmpty()?"No activity":android.text.TextUtils.join("\n",e.log));
        Call c=e.primary();lockUi(c);callPanel.setVisibility(c==null?View.GONE:View.VISIBLE);if(c==null){displayed=null;displayedState=-1;return;}int s=c.getState();CallAudioState audio=e.service==null?null:e.service.getCallAudioState();boolean muted=audio!=null&&audio.isMuted(),speaker=audio!=null&&audio.getRoute()==CallAudioState.ROUTE_SPEAKER;
        callTitle.setText(CallEngine.state(c)+"\n"+CallEngine.number(c));if(c==displayed&&s==displayedState&&muted==displayedMuted&&speaker==displayedSpeaker)return;displayed=c;displayedState=s;displayedMuted=muted;displayedSpeaker=speaker;callControls.removeAllViews();
        if(s==Call.STATE_RINGING){button(callControls,"Answer",TEAL,()->c.answer(VideoProfile.STATE_AUDIO_ONLY));button(callControls,"Decline",RED,()->c.reject(false,null));return;}
        if(s==Call.STATE_SELECT_PHONE_ACCOUNT && granted(Manifest.permission.READ_PHONE_STATE)){List<PhoneAccountHandle> accounts=getSystemService(TelecomManager.class).getCallCapablePhoneAccounts();int j=0;for(PhoneAccountHandle account:accounts){PhoneAccount a=getSystemService(TelecomManager.class).getPhoneAccount(account);String label=a==null?"SIM "+(++j):String.valueOf(a.getLabel());button(callControls,label,TEAL,()->c.phoneAccountSelected(account,false));}}
        if((s==Call.STATE_DIALING||s==Call.STATE_CONNECTING)&&e.service!=null){button(callControls,speaker?"Earpiece":"Speaker",MUTED,()->{if(e.service!=null)e.service.setAudioRoute(speaker?CallAudioState.ROUTE_WIRED_OR_EARPIECE:CallAudioState.ROUTE_SPEAKER);});}
        if(s==Call.STATE_ACTIVE||s==Call.STATE_HOLDING){
            if(c.getDetails().can(Call.Details.CAPABILITY_HOLD))button(callControls,s==Call.STATE_HOLDING?"Resume":"Hold",MUTED,()->{if(c.getState()==Call.STATE_HOLDING)c.unhold();else c.hold();});
            if(e.service!=null){button(callControls,muted?"Unmute":"Mute",MUTED,()->{if(e.service!=null)e.service.setMuted(!muted);});button(callControls,speaker?"Earpiece":"Speaker",MUTED,()->{if(e.service!=null)e.service.setAudioRoute(speaker?CallAudioState.ROUTE_WIRED_OR_EARPIECE:CallAudioState.ROUTE_SPEAKER);});}
            button(callControls,"DTMF keypad",MUTED,()->keypad(c));
        }
        if(s!=Call.STATE_DISCONNECTED&&s!=Call.STATE_DISCONNECTING)button(callControls,"End call",RED,()->{if(e.running)e.stop("Call manually ended");c.disconnect();});
    }
    private void keypad(Call c){LinearLayout panel=column();for(String line:new String[]{"123","456","789","*0#"}){LinearLayout row=new LinearLayout(this);for(char digit:line.toCharArray()){Button b=new Button(this);b.setText(String.valueOf(digit));row.addView(b,new LinearLayout.LayoutParams(0,-2,1));b.setOnClickListener(v->{if(c.getState()==Call.STATE_ACTIVE){c.playDtmfTone(digit);e.h.postDelayed(c::stopDtmfTone,150);}});}panel.addView(row);}new AlertDialog.Builder(this).setTitle("DTMF keypad").setView(panel).setPositiveButton("Close",null).show();}
}
