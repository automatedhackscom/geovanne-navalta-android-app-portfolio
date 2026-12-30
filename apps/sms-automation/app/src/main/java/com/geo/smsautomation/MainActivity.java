package com.geo.smsautomation;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.content.res.ColorStateList;
import android.animation.ObjectAnimator;
import android.animation.AnimatorSet;
import android.animation.StateListAnimator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.net.Uri;
import android.os.*;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.telephony.SmsManager;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.*;

public final class MainActivity extends Activity {
    private static final int BG=0xff10151f,PANEL=0xff1b2331,GOLD=0xffe7c681,WHITE=0xfff5f2eb,MUTED=0xffb4bfce;
    private static final int TXT=10, CONTACT_PERMISSION=20, SMS_PERMISSION=21;
    private EditText recipients,message; private TextView dateLabel,summary,permissions,metrics; private LinearLayout history; private long due=0;
    private TextView status,paceLabel,nextLabel; private ProgressBar busyBar;
    private boolean busy=false; private String lastHistory="";
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ArrayList<Button> animatedButtons=new ArrayList<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable refreshLoop=new Runnable(){public void run(){refresh();handler.postDelayed(this,5000);}};
    private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    private GradientDrawable shape(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private TextView text(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private void add(LinearLayout v,View child,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);v.addView(child,lp);}
    private LinearLayout panel(LinearLayout parent){LinearLayout p=vertical();p.setBackground(shape(PANEL,18));p.setPadding(dp(16),dp(16),dp(16),dp(16));add(parent,p,14);return p;}
    private Button button(String label,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(primary?BG:WHITE);
        StateListDrawable base=new StateListDrawable();base.addState(new int[]{-android.R.attr.state_enabled},shape(0xff525965,12));base.addState(new int[]{android.R.attr.state_pressed},shape(primary?0xffc7a66a:0xff52647a,12));base.addState(new int[]{},shape(primary?GOLD:0xff303c4d,12));
        b.setBackgroundTintList(null);b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary?0x55000000:0x55ffffff),base,shape(Color.WHITE,12)));b.setMinHeight(dp(48));b.setPadding(dp(12),dp(9),dp(12),dp(9));
        applyMotion(b);animatedButtons.add(b);
        b.setOnClickListener(v->{if(busy){toast("Please wait for the current operation");return;}feedback(v,label);try{action.run();}catch(RuntimeException e){toast("Action failed: "+e.getClass().getSimpleName());}});return b;
    }
    private void applyMotion(Button b){
        b.setStateListAnimator(null);b.setScaleX(1f);b.setScaleY(1f);
        if(!Preferences.get(this).motion)return;
        StateListAnimator states=new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed,android.R.attr.state_enabled},scale(b,.96f,85));
        states.addState(new int[]{},scale(b,1f,155));b.setStateListAnimator(states);
    }
    private AnimatorSet scale(View v,float value,long duration){AnimatorSet set=new AnimatorSet();set.playTogether(ObjectAnimator.ofFloat(v,"scaleX",value),ObjectAnimator.ofFloat(v,"scaleY",value));set.setDuration(duration);return set;}
    private void feedback(View v,String label){if(Preferences.get(this).haptic)v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);if(status!=null){status.setText(label.replace('\n',' ') + " • selected");}}
    private void setBusy(boolean value,String label){busy=value;if(busyBar!=null)busyBar.setVisibility(value?View.VISIBLE:View.GONE);if(status!=null)status.setText(label);}
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    @Override protected void onDestroy(){io.shutdown();super.onDestroy();}
    
    private void pair(LinearLayout p,Button a,Button b){LinearLayout row=new LinearLayout(this);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(5);row.addView(a,lp);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-2,1);rp.leftMargin=dp(5);row.addView(b,rp);add(p,row,8);}
    private EditText field(String hint,int minLines){EditText e=new EditText(this);e.setTextColor(WHITE);e.setHintTextColor(MUTED);e.setHint(hint);e.setTextSize(15);e.setGravity(Gravity.TOP|Gravity.START);e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);e.setMinLines(minLines);e.setMaxLines(7);e.setPadding(dp(12),dp(12),dp(12),dp(12));e.setBackground(shape(0xff111925,10));return e;}
    @Override public void onCreate(Bundle saved){super.onCreate(saved);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);LinearLayout root=vertical();root.setPadding(dp(18),dp(20),dp(18),dp(28));scroll.addView(root);setContentView(scroll);
        // Android 15 edge-to-edge: protect content from system bars.
        root.setOnApplyWindowInsetsListener((v,insets)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(18)+bars.left,dp(20)+bars.top,dp(18)+bars.right,dp(28)+bars.bottom);}return insets;});
        add(root,text("G E O   /   C O M M U N I C A T I O N S",11,GOLD,true),0);add(root,text("SMS Automation",30,WHITE,true),8);add(root,text("Private, scheduled messaging • local SIM",14,MUTED,false),4);
        LinearLayout dash=panel(root);add(dash,text("QUEUE OVERVIEW",12,GOLD,true),0);metrics=text("Loading…",19,WHITE,true);add(dash,metrics,10);permissions=text("",13,MUTED,false);add(dash,permissions,8);pair(dash,button("SMS permission",false,this::requestSms),button("Exact alarms",false,this::requestAlarm));
        nextLabel=text("",13,GOLD,false);add(dash,nextLabel,8);status=text("Ready",13,MUTED,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(dash,status,8);busyBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);busyBar.setIndeterminate(true);busyBar.setIndeterminateTintList(ColorStateList.valueOf(GOLD));busyBar.setVisibility(View.GONE);add(dash,busyBar,4);
        LinearLayout prefs=panel(root);add(prefs,text("Sending preferences",20,WHITE,true),0);paceLabel=text("",13,MUTED,false);add(prefs,paceLabel,8);pair(prefs,button("Configure rate",false,this::settings),button("Pause / resume",false,this::togglePause));
        LinearLayout compose=panel(root);add(compose,text("01 / Recipients",20,WHITE,true),0);add(compose,text("Select consenting contacts or import a TXT list. Review every number before sending.",13,MUTED,false),6);
        pair(compose,button("Choose contacts",false,this::requestContacts),button("Import TXT",false,this::openTxt));recipients=field("One phone number per line",4);add(compose,recipients,10);summary=text("",13,GOLD,false);add(compose,summary,7);
        LinearLayout body=panel(root);add(body,text("02 / Message",20,WHITE,true),0);message=field("Type your SMS message…",4);add(body,message,10);add(body,text("Up to 3 SMS segments per recipient. Carrier charges may apply.",12,MUTED,false),6);
        LinearLayout timing=panel(root);add(timing,text("03 / Delivery schedule",20,WHITE,true),0);dateLabel=text("As soon as permitted",16,GOLD,true);add(timing,dateLabel,8);pair(timing,button("Pick date & time",false,this::pickDate),button("Send now",false,()->{due=0;updateDate();toast("Send now selected. Review to authorize.");}));add(timing,text("Batch starts when Android permits. Current sending preferences apply to all queued recipients.",13,MUTED,false),10);add(timing,button("Review & authorize",true,this::review),14);
        LinearLayout safety=panel(root);add(safety,text("Recipient controls",18,WHITE,true),0);add(safety,text("Block numbers that withdraw permission. Queued messages to blocked numbers are canceled.",13,MUTED,false),6);add(safety,button("Manage blocked numbers",false,this::manageBlocks),10);
        LinearLayout log=panel(root);add(log,text("Activity & scheduled batches",20,WHITE,true),0);add(log,text("Latest 100 batches. Tap a batch to inspect or cancel queued recipients.",13,MUTED,false),6);history=vertical();add(log,history,5);
        recipients.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){updateCount();}public void afterTextChanged(Editable e){}});
        if(saved!=null){recipients.setText(saved.getString("recipients",""));message.setText(saved.getString("message",""));due=saved.getLong("due",0);}
        updateDate();updateCount();refresh();
        if(Preferences.get(this).motion){root.setAlpha(0f);root.setTranslationY(dp(8));root.animate().alpha(1f).translationY(0f).setDuration(220).start();}
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("recipients",recipients.getText().toString());out.putString("message",message.getText().toString());out.putLong("due",due);}
    @Override protected void onResume(){super.onResume();DispatchReceiver.schedule(this);handler.removeCallbacks(refreshLoop);handler.post(refreshLoop);}
    @Override protected void onPause(){handler.removeCallbacks(refreshLoop);super.onPause();}
    private void toast(String s){if(status!=null)status.setText(s);Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void requestSms(){if(DispatchReceiver.smsAllowed(this)){toast("SMS permission already granted");return;}requestPermissions(new String[]{Manifest.permission.SEND_SMS},SMS_PERMISSION);}
    private void requestAlarm(){if(Build.VERSION.SDK_INT>=31&&!DispatchReceiver.exact(this)){try{startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}catch(ActivityNotFoundException e){toast("Open Android settings > Alarms & reminders.");}}else toast("Exact alarm access is available.");}
    private void requestContacts(){if(checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},CONTACT_PERMISSION);else chooseContacts();}
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] results){super.onRequestPermissionsResult(req,p,results);if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED){if(req==CONTACT_PERMISSION)chooseContacts();else if(req==SMS_PERMISSION)DispatchReceiver.schedule(this);}else toast("Permission was not granted. Check app permissions in Android settings.");refresh();}
    private void chooseContacts(){
        if(busy)return;setBusy(true,"Loading contacts…");toast("Loading contacts…");
        io.execute(()->{ArrayList<String> labels=new ArrayList<>(),numbers=new ArrayList<>();HashSet<String> seen=new HashSet<>();String error=null;
            try(Cursor c=getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,ContactsContract.CommonDataKinds.Phone.NUMBER},null,null,ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME+" COLLATE NOCASE")){
                if(c!=null)while(c.moveToNext()){String n=Rules.normalize(c.getString(1));if(n!=null&&seen.add(n)){numbers.add(n);labels.add(c.getString(0)+"  •  "+n);}}
            }catch(RuntimeException e){error="Unable to load contacts";}final String failure=error;
            runOnUiThread(()->{if(!alive())return;setBusy(false,"Contacts loaded");if(failure!=null){toast(failure);return;}if(labels.isEmpty()){toast("No valid phone numbers found");return;}
                boolean[] checked=new boolean[numbers.size()];new AlertDialog.Builder(this).setTitle("Choose consenting contacts").setMultiChoiceItems(labels.toArray(new String[0]),checked,(dialog,which,isChecked)->checked[which]=isChecked).setPositiveButton("Add selected",(d,w)->{LinkedHashSet<String> selected=new LinkedHashSet<>();for(int i=0;i<checked.length;i++)if(checked[i])selected.add(numbers.get(i));append(selected);toast(selected.size()+" contacts selected");}).setNegativeButton("Cancel",null).show();});
        });
    }
    private void openTxt(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("text/*").addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(i,TXT);}catch(ActivityNotFoundException e){toast("No file picker available");}}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req!=TXT)return;if(result!=RESULT_OK||data==null||data.getData()==null){toast("TXT selection canceled");return;}
        Uri uri=data.getData();setBusy(true,"Reading TXT file…");toast("Reading TXT file…");
        io.execute(()->{try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("File unavailable");byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>262144)throw new IOException("TXT exceeds 256 KiB");out.write(buffer,0,n);}Rules.Parsed parsed=Rules.parse(out.toString(StandardCharsets.UTF_8.name()));
            runOnUiThread(()->{if(!alive())return;setBusy(false,"Import finished");append(parsed.numbers);toast("Imported "+parsed.numbers.size()+" unique numbers; "+parsed.invalid+" invalid, "+parsed.duplicate+" duplicates skipped.");});
        }catch(IOException|RuntimeException e){runOnUiThread(()->{if(!alive())return;setBusy(false,"Import failed");toast("Import failed: "+e.getMessage());});}});
    }
    private void append(Collection<String> nums){if(nums.isEmpty())return;String prior=recipients.getText().toString();StringBuilder s=new StringBuilder(prior);if(s.length()>0&&!prior.endsWith("\n"))s.append('\n');s.append(String.join("\n",nums));recipients.setText(s.toString());}
    private void updateCount(){Rules.Parsed p=Rules.parse(recipients.getText().toString());summary.setText(p.numbers.size()+" unique • "+p.invalid+" invalid • "+p.duplicate+" duplicate • max "+Preferences.get(this).batch+" per batch");}
    private void updateDate(){dateLabel.setText(due==0?"As soon as permitted":DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(due)));}
    private void pickDate(){Calendar initial=Calendar.getInstance();if(due>0)initial.setTimeInMillis(due);DatePickerDialog dpd=new DatePickerDialog(this,(v,y,m,d)->{Calendar c=Calendar.getInstance();c.set(y,m,d);new TimePickerDialog(this,(tv,h,min)->{c.set(Calendar.HOUR_OF_DAY,h);c.set(Calendar.MINUTE,min);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);if(c.getTimeInMillis()<=System.currentTimeMillis()){toast("Select a future date and time");return;}due=c.getTimeInMillis();updateDate();toast("Schedule selected");},initial.get(Calendar.HOUR_OF_DAY),initial.get(Calendar.MINUTE),android.text.format.DateFormat.is24HourFormat(this)).show();},initial.get(Calendar.YEAR),initial.get(Calendar.MONTH),initial.get(Calendar.DAY_OF_MONTH));dpd.getDatePicker().setMinDate(System.currentTimeMillis()-1000);dpd.show();}
    private void review(){
        if(!DispatchReceiver.smsAllowed(this)){toast("Grant SMS permission, then review again");requestSms();return;}
        Rules.Parsed p=Rules.parse(recipients.getText().toString());String body=message.getText().toString().trim();
        if(p.invalid>0){toast("Remove invalid numbers before continuing");return;}
        int initial=p.numbers.size();p.numbers.removeIf(n->Store.get(this).blocked(n));int excluded=initial-p.numbers.size();
        if(p.numbers.isEmpty()||p.numbers.size()>Preferences.get(this).batch){toast("Choose 1–"+Preferences.get(this).batch+" eligible recipients per batch");return;}
        if(body.isEmpty()){toast("Enter a message");return;}
        int segments;try{SmsManager sms=Build.VERSION.SDK_INT>=31?getSystemService(SmsManager.class):SmsManager.getDefault();segments=sms.divideMessage(body).size();}catch(RuntimeException e){toast("SMS service not available");return;}
        if(segments<1||segments>Rules.MAX_PARTS){toast("Message exceeds "+Rules.MAX_PARTS+" SMS segments");return;}
        long when=due==0?System.currentTimeMillis():due;if(due>0&&when<=System.currentTimeMillis()){toast("Scheduled time has passed; choose a new time");return;}
        LinearLayout content=vertical();content.setPadding(dp(20),dp(12),dp(20),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(content);
        add(content,text(p.numbers.size()+" recipients • "+(segments*p.numbers.size())+" SMS segments\n"+DateFormat.getDateTimeInstance().format(new Date(when))+(excluded>0?"\nBlocked numbers excluded: "+excluded:"")+(!DispatchReceiver.exact(this)?"\nExact alarm access missing; sending may be delayed.":""),14,WHITE,false),0);
        add(content,text("MESSAGE\n"+body+"\n\nRECIPIENTS\n"+String.join("\n",p.numbers),14,WHITE,false),12);
        CheckBox consent=new CheckBox(this);consent.setText("I confirm these recipients have agreed to receive this message. I authorize the scheduled SMS and possible carrier charges.");add(content,consent,12);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Confirm SMS batch").setView(scroll).setNegativeButton("Back",null).setPositiveButton("Authorize",null).create();dialog.show();Button positive=dialog.getButton(AlertDialog.BUTTON_POSITIVE);positive.setEnabled(false);consent.setOnCheckedChangeListener((v,checked)->positive.setEnabled(checked));positive.setOnClickListener(v->{if(!consent.isChecked()||!positive.isEnabled())return;positive.setEnabled(false);positive.setText("Saving…");long id;try{id=Store.get(this).addBatch(p.numbers,body,when);}catch(RuntimeException e){positive.setEnabled(true);positive.setText("Authorize");toast("Could not queue: "+e.getMessage());return;}
            dialog.dismiss();recipients.setText("");message.setText("");due=0;updateDate();
            try{DispatchReceiver.schedule(this);refresh();toast("Batch #"+id+" authorized"+(Preferences.get(this).paused?" • queue paused":""));}catch(RuntimeException e){toast("Batch #"+id+" saved; reopen app to re-arm schedule. Do not submit again.");}});
    }
    private void refresh(){
        if(history==null)return;Store db=Store.get(this);Pace p=Preferences.get(this);
        metrics.setText(db.count("QUEUED")+" queued  ·  "+db.count("SENT")+" sent  ·  "+(db.count("FAILED")+db.count("UNKNOWN"))+" issues");
        permissions.setText("SMS: "+(DispatchReceiver.smsAllowed(this)?"allowed":"not granted")+"  /  Alarms: "+(DispatchReceiver.exact(this)?"exact access":"inexact fallback"));
        paceLabel.setText(p.summary());long next=db.nextDue(System.currentTimeMillis());
        nextLabel.setText(p.paused?"Queue paused • submitted messages cannot be recalled":!DispatchReceiver.smsAllowed(this)?"SMS permission required":next==0?"No pending alarms":"Next queue check: "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.MEDIUM).format(new Date(Math.max(next,System.currentTimeMillis()))));
        ArrayList<Long> ids=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        try(Cursor c=db.batches()){while(c.moveToNext()){long id=c.getLong(0);String body=c.getString(1);if(body.length()>70)body=body.substring(0,70)+"…";String label="#"+id+" • "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(c.getLong(2)))+"\n"+body+"\n"+c.getInt(4)+" queued / "+c.getInt(5)+" sent / "+c.getInt(6)+" issues / "+c.getInt(7)+" pending / "+c.getInt(8)+" canceled";ids.add(id);labels.add(label);}}
        String snapshot=labels.toString();if(snapshot.equals(lastHistory))return;for(int j=0;j<history.getChildCount();j++)if(history.getChildAt(j).isPressed())return;lastHistory=snapshot;
        for(int j=0;j<history.getChildCount();j++)animatedButtons.remove(history.getChildAt(j));history.removeAllViews();
        for(int j=0;j<ids.size();j++){long id=ids.get(j);Button b=button(labels.get(j),false,()->showBatch(id));b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);add(history,b,8);}
        if(history.getChildCount()==0)add(history,text("No scheduled batches yet.",14,MUTED,false),10);
    }
    private EditText settingNumber(LinearLayout parent,String label,int current){add(parent,text(label,13,MUTED,true),10);EditText field=field("",1);field.setInputType(InputType.TYPE_CLASS_NUMBER);field.setSingleLine(true);field.setText(Integer.toString(current));add(parent,field,3);return field;}
    private int number(EditText field,int min,int max){try{int n=Integer.parseInt(field.getText().toString().trim());if(n<min||n>max)throw new NumberFormatException();field.setError(null);return n;}catch(NumberFormatException ex){field.setError("Enter "+min+"–"+max);throw new IllegalArgumentException("Check the highlighted setting");}}
    private void settings(){
        Pace p=Preferences.get(this);LinearLayout form=vertical();form.setPadding(dp(20),dp(4),dp(20),dp(16));ScrollView scroll=new ScrollView(this);scroll.addView(form);
        add(form,text("Set the recipient attempt rate. All limits apply together; carrier and Android restrictions can cause additional delays. Multipart messages can incur multiple SMS charges.",13,MUTED,false),0);
        EditText seconds=settingNumber(form,"Minimum seconds between recipients (15–3600)",p.seconds), minute=settingNumber(form,"Maximum recipients per minute (1–4)",p.minute), hour=settingNumber(form,"Maximum recipients per rolling hour (1–20)",p.hour), day=settingNumber(form,"Maximum recipients per rolling 24 hours (1–50)",p.day), batch=settingNumber(form,"Maximum recipients in new batch (1–25)",p.batch);
        Switch motion=new Switch(this);motion.setText("Button and screen animations");motion.setChecked(p.motion);add(form,motion,12);Switch haptic=new Switch(this);haptic.setText("Haptic feedback");haptic.setChecked(p.haptic);add(form,haptic,8);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Sending preferences").setView(scroll).setNegativeButton("Cancel",null).setNeutralButton("Reset",null).setPositiveButton("Save",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{seconds.setText("60");minute.setText("1");hour.setText("20");day.setText("50");batch.setText("25");motion.setChecked(true);haptic.setChecked(true);toast("Defaults restored in form. Tap Save to apply.");});
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{int s=number(seconds,15,3600),m=number(minute,1,4),h=number(hour,1,20),dy=number(day,1,50),b=number(batch,1,25);Pace current=Preferences.get(this);Preferences.save(this,new Pace(s,m,h,dy,b,current.paused,motion.isChecked(),haptic.isChecked()));for(Button btn:animatedButtons)applyMotion(btn);updateCount();DispatchReceiver.schedule(this);refresh();d.dismiss();toast("Sending preferences saved");}catch(IllegalArgumentException e){toast(e.getMessage());}});
    }
    private void togglePause(){Pace p=Preferences.get(this);boolean pause=!p.paused;new AlertDialog.Builder(this).setTitle(pause?"Pause queued SMS?":"Resume authorized queue?").setMessage(pause?"No new recipients will be submitted while paused. Already submitted SMS cannot be recalled.":"Existing authorized messages may start sending when eligible, using current preferences.").setNegativeButton("Back",null).setPositiveButton(pause?"Pause":"Resume",(d,w)->{Pace current=Preferences.get(this);Preferences.save(this,new Pace(current.seconds,current.minute,current.hour,current.day,current.batch,pause,current.motion,current.haptic));DispatchReceiver.schedule(this);refresh();toast(pause?"SMS queue paused":"SMS queue resumed");}).show();}
    private void showBatch(long id){Store db=Store.get(this);StringBuilder details=new StringBuilder();try(Cursor c=db.details(id)){while(c.moveToNext())details.append(c.getString(0)).append("  •  ").append(c.getString(1)).append('\n').append(c.getString(2)).append("\n\n");}new AlertDialog.Builder(this).setTitle("Batch #"+id).setMessage(details.toString()).setPositiveButton("Close",null).setNeutralButton("Cancel queued",(d,w)->new AlertDialog.Builder(this).setTitle("Cancel remaining SMS?").setMessage("Already submitted SMS cannot be recalled.").setNegativeButton("Back",null).setPositiveButton("Cancel batch",(a,b)->{db.cancel(id);DispatchReceiver.schedule(this);refresh();toast("Queued recipients canceled");}).show()).show();}
    private void manageBlocks(){Store db=Store.get(this);ArrayList<String> blocked=new ArrayList<>();try(Cursor c=db.blocks()){while(c.moveToNext())blocked.add(c.getString(0));}new AlertDialog.Builder(this).setTitle("Blocked recipients").setItems(blocked.toArray(new String[0]),(d,w)->new AlertDialog.Builder(this).setTitle("Unblock "+blocked.get(w)+"?").setMessage("Previously canceled messages stay canceled.").setNegativeButton("Back",null).setPositiveButton("Unblock",(a,b)->{db.unblock(blocked.get(w));refresh();toast("Recipient unblocked");}).show()).setPositiveButton("Block number",(d,w)->{EditText input=field("Phone number",1);new AlertDialog.Builder(this).setTitle("Add to blocklist").setView(input).setNegativeButton("Back",null).setPositiveButton("Block",(a,b)->{String n=Rules.normalize(input.getText().toString());if(n==null){toast("Invalid phone number");return;}db.block(n);DispatchReceiver.schedule(this);refresh();toast("Recipient blocked");}).show();}).setNegativeButton("Close",null).show();}
}
