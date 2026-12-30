package com.geo.hotspotmanager;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import org.json.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int BG=0xff09121f,CARD=0xff112538,CARD2=0xff163047,TEXT=0xffe8f5ff,MUTED=0xff9cb1c3,GREEN=0xff4ce3a4,BLUE=0xff6ecaff,RED=0xffff9b9b;
    static final int PICK_FILE=70,EXPORT=71,SAVE_FILE=72,PERMS=80;
    Data data; LinearLayout root,content,nav; ScrollView scroll;
    String tab="Home";TextView live;TextView attachedLabel;EditText draftTitle,draftBody,draftUrl;
    JSONObject attachment; JSONArray chosen=null; boolean all=true;
    long scheduled=0; TextView scheduleLabel,recipientsLabel;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Handler handler=new Handler(Looper.getMainLooper());
    volatile boolean dead=false;String exportContent="",downloadId="";
    final Runnable update=new Runnable(){public void run(){if(!dead){refreshLive();handler.postDelayed(this,1200);}}};
    @Override public void onCreate(Bundle state){super.onCreate(state);data=Data.get(this);HotspotService.channels(this);build();handler.post(update);}
    @Override protected void onDestroy(){dead=true;handler.removeCallbacksAndMessages(null);worker.shutdownNow();super.onDestroy();}
    int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    GradientDrawable shape(int color,int radius,int stroke){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(1),stroke);return g;}
    void gap(LinearLayout l,int h){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    TextView txt(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setLineSpacing(dp(2),1);return t;}
    void addText(LinearLayout l,String s,int size,int color,boolean bold){l.addView(txt(s,size,color,bold));}
    TextView heading(LinearLayout l,String label){TextView t=txt(label,21,TEXT,true);l.addView(t);gap(l,10);return t;}
    void caption(LinearLayout l,String text){addText(l,text,13,MUTED,false);gap(l,8);}
    LinearLayout card(LinearLayout parent){LinearLayout c=column();c.setPadding(dp(16),dp(16),dp(16),dp(16));c.setBackground(shape(CARD,18,0xff264058));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);parent.addView(c,p);return c;}
    Button button(LinearLayout l,String s,boolean accent,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextSize(14);b.setTextColor(accent?BG:TEXT);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x337fffff),shape(accent?GREEN:CARD2,13,0),null));b.setMinHeight(dp(48));b.setPadding(dp(12),dp(9),dp(12),dp(9));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);l.addView(b,p);b.setOnClickListener(v->action.run());return b;}
    EditText input(LinearLayout l,String label,String value,boolean multi){addText(l,label,13,MUTED,true);EditText e=new EditText(this);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setTextSize(15);e.setText(value);e.setSingleLine(!multi);if(multi){e.setMinLines(3);e.setGravity(Gravity.TOP);}e.setBackground(shape(BG,12,0xff314b60));e.setPadding(dp(12),dp(10),dp(12),dp(10));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(5);p.bottomMargin=dp(12);l.addView(e,p);return e;}
    Spinner spin(LinearLayout l,String title,String[] list){addText(l,title,13,MUTED,true);Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,list);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setBackground(shape(CARD2,10,0));l.addView(s,new LinearLayout.LayoutParams(-1,dp(48)));gap(l,10);return s;}
    CheckBox check(LinearLayout l,String label,boolean checked){CheckBox b=new CheckBox(this);b.setText(label);b.setTextColor(TEXT);b.setChecked(checked);l.addView(b);return b;}
    String value(EditText t){return t.getText().toString().trim();}
    String selected(Spinner s){return String.valueOf(s.getSelectedItem());}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void alert(String title,String text){new AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("OK",null).show();}
    void confirm(String title,String text,Runnable run){new AlertDialog.Builder(this).setTitle(title).setMessage(text).setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->run.run()).show();}
    void clip(String label,String s){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(label,s));toast("Copied");}
    void cmd(String action){cmd(action,null);}void cmd(String action,String arg){try{HotspotService.command(this,action,arg);}catch(Exception e){alert("Service not started",e.toString());}}
    void permissions(){
        ArrayList<String> p=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=33){if(checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.NEARBY_WIFI_DEVICES);if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.POST_NOTIFICATIONS);}
        else if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if(!p.isEmpty())requestPermissions(p.toArray(new String[0]),PERMS);else toast("Required runtime permissions granted");
    }
    void startLocal(){if((Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)!=PackageManager.PERMISSION_GRANTED)||(Build.VERSION.SDK_INT<33&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)){permissions();toast("Allow permission, then tap Start again.");return;}cmd(HotspotService.LOCAL_ON);}
    void build(){
        root=column();root.setBackgroundColor(BG);setContentView(root);
        root.setOnApplyWindowInsetsListener((v,insets)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars());v.setPadding(i.left,i.top,i.right,i.bottom);}else v.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());return insets;});
        LinearLayout header=row();header.setPadding(dp(18),dp(14),dp(18),dp(12));
        TextView mark=txt("◉",30,GREEN,true);header.addView(mark);LinearLayout titles=column();titles.setPadding(dp(12),0,0,0);addText(titles,"Geo WiFi Hotspot",23,TEXT,true);addText(titles,"NETWORK CONTROL CENTER",11,GREEN,true);header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
        scroll=new ScrollView(this);scroll.setFillViewport(true);content=column();content.setPadding(dp(15),dp(6),dp(15),dp(20));scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);nav=row();nav.setPadding(dp(9),dp(7),dp(9),dp(7));hs.addView(nav);root.addView(hs);render();
    }
    void render(){
        content.removeAllViews();nav.removeAllViews();live=null;
        String[] names={"Home","Devices","Messages","Receiver","Automation","Traffic","Settings"};
        for(String n:names){TextView t=txt(n,13,n.equals(tab)?BG:MUTED,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(13),dp(12),dp(13),dp(12));t.setBackground(shape(n.equals(tab)?GREEN:CARD,12,0));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.rightMargin=dp(4);nav.addView(t,p);t.setOnClickListener(v->{if(!tab.equals(n)){tab=n;render();scroll.scrollTo(0,0);}});}
        switch(tab){case "Home":home();break;case "Devices":devices();break;case "Messages":messages();break;case "Receiver":receiver();break;case "Automation":automation();break;case "Traffic":traffic();break;case "Settings":settings();break;}
        refreshLive();
    }
    void refreshLive(){
        if(live==null)return;HotspotService s=HotspotService.current;
        if("Home".equals(tab))live.setText(s==null?"●  MONITOR OFFLINE\nStart monitor to enable background features.":"●  MONITOR ACTIVE\n"+s.status+"\n"+s.tetherStatus+"\n"+String.format(Locale.US,"↓ %.2f Mbps      ↑ %.2f Mbps\n%d paired online  ·  %d%% battery  ·  %.1f°C",s.rxMbps,s.txMbps,data.online(),s.battery,s.temperature));
        if("Receiver".equals(tab))live.setText(s==null?"Receiver not running":s.receiverStatus);
        if("Traffic".equals(tab))live.setText(s==null?"Start monitoring to collect samples.":String.format(Locale.US,"↓ %.2f Mbps   ↑ %.2f Mbps\nDevice RX %s · TX %s\nBattery %d%% · %.1f°C",s.rxMbps,s.txMbps,bytes(s.rxBytes),bytes(s.txBytes),s.battery,s.temperature));
        if("Devices".equals(tab))live.setText(data.online()+" active paired receivers");
    }
    static String bytes(long n){if(n<0)return "Unavailable";return String.format(Locale.US,"%.2f MB",n/1048576.0);}
    void home(){
        LinearLayout c=card(content);addText(c,"LIVE STATUS",12,GREEN,true);gap(c,8);live=txt("",19,TEXT,true);c.addView(live);
        button(c,"Start background monitor",true,()->cmd(HotspotService.START));button(c,"Stop monitoring & app hotspot",false,()->confirm("Stop service?","Stops local hotspot, host messaging, polling and rules.",()->cmd(HotspotService.STOP)));
        c=card(content);heading(c,"Hotspot control");caption(c,"Internet sharing is managed by Android. App-created local hotspot does not provide internet.");
        button(c,"Open Android internet hotspot settings",true,this::tetherSettings);
        button(c,"Start local-only hotspot",false,this::startLocal);button(c,"Stop local-only hotspot",false,()->cmd(HotspotService.LOCAL_OFF));
        button(c,"Show local hotspot credentials & QR",false,()->{HotspotService s=HotspotService.current;if(s==null||s.reservation==null){toast("Start local hotspot first");return;}qrDialog("Local-only hotspot",s.ssid,s.password,NetworkTools.wifiQr(s.ssid,s.password,s.password.isEmpty()?"nopass":"WPA"));});
        c=card(content);heading(c,"Message host");caption(c,"Start the server only on your trusted private hotspot/LAN. Other devices join using the code and host address. Local HTTP is not end-to-end encrypted.");
        HotspotService s=HotspotService.current;
        addText(c,s!=null&&s.server!=null?"http://"+s.server.ip+":"+LocalServer.PORT:"Server not selected / running",16,BLUE,true);
        button(c,"Choose interface & start server",true,this::chooseHost);button(c,"Stop message server",false,()->cmd(HotspotService.SERVER_OFF));
        button(c,"Show browser URL, QR & pairing code",false,()->{HotspotService h=HotspotService.current;if(h==null||h.server==null){toast("Start server first");return;}String url="http://"+h.server.ip+":"+LocalServer.PORT;qrDialog("Browser receiver",url,"Pairing code: "+data.prefs.getString("pair",""),url);});
        button(c,"Copy pairing code",false,()->clip("Geo pairing",data.prefs.getString("pair","")));
        c=card(content);heading(c,"Quick tools");button(c,"Wi-Fi sharing QR / password generator",false,this::wifiQr);button(c,"Network diagnostics",false,()->{tab="Traffic";render();});button(c,"Request Android permissions",false,this::permissions);
    }
    void tetherSettings(){try{startActivity(new Intent("android.settings.TETHER_SETTINGS"));}catch(Exception e){startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));}}
    void chooseHost(){
        List<String> ips=NetworkTools.privateIps();
        if(ips.isEmpty()){alert("No private address","Turn on Android hotspot or local-only hotspot first; then refresh.");return;}
        new AlertDialog.Builder(this).setTitle("Select the hotspot interface").setItems(ips.toArray(new String[0]),(d,i)->confirm("Start local HTTP server?","Bind to "+ips.get(i)+". Use a trusted WPA-protected network. Pairing and files travel over local HTTP.",()->cmd(HotspotService.SERVER_ON,NetworkTools.ipOnly(ips.get(i))))).show();
    }
    void qrDialog(String title,String name,String pass,String payload){
        LinearLayout l=column();l.setPadding(dp(20),dp(10),dp(20),dp(12));addText(l,name,16,TEXT,true);addText(l,pass,14,MUTED,false);
        try{BitMatrix m=new MultiFormatWriter().encode(payload,BarcodeFormat.QR_CODE,480,480);Bitmap b=Bitmap.createBitmap(480,480,Bitmap.Config.ARGB_8888);int[] colors=new int[480*480];for(int y=0;y<480;y++)for(int x=0;x<480;x++)colors[y*480+x]=m.get(x,y)?Color.BLACK:Color.WHITE;b.setPixels(colors,0,480,0,0,480,480);ImageView img=new ImageView(this);img.setImageBitmap(b);l.addView(img,new LinearLayout.LayoutParams(-1,dp(245)));}catch(Exception e){addText(l,"QR generation failed",14,RED,false);}
        new AlertDialog.Builder(this).setTitle(title).setView(l).setPositiveButton("Copy details",(d,w)->clip(title,name+"\n"+pass)).setNegativeButton("Close",null).show();
    }
    void wifiQr(){
        LinearLayout l=column();l.setPadding(dp(18),dp(8),dp(18),0);EditText ss=input(l,"SSID",data.prefs.getString("profile_ssid","Geo_Hotspot"),false),pw=input(l,"Password",NetworkTools.password(),false);Spinner type=spin(l,"Security",new String[]{"WPA","WEP","nopass"});button(l,"Generate new password",false,()->pw.setText(NetworkTools.password()));
        new AlertDialog.Builder(this).setTitle("Wi-Fi credentials (manual)").setView(l).setPositiveButton("Generate QR",(d,w)->qrDialog("Wi-Fi QR",value(ss),value(pw),NetworkTools.wifiQr(value(ss),value(pw),selected(type)))).setNegativeButton("Cancel",null).show();
    }
    void devices(){
        LinearLayout c=card(content);heading(c,"Paired receivers");live=txt("",18,GREEN,true);c.addView(live);caption(c,"This is the authenticated Geo messaging registry — not Android's full Wi-Fi client list. Online means a request within 30 seconds.");
        button(c,"Refresh paired devices",false,this::render);button(c,"Open Android connected devices",false,this::tetherSettings);
        JSONArray a=data.list("clients");
        if(a.length()==0)caption(c,"No paired devices yet. Start a host server, then pair on another phone.");
        for(int i=0;i<a.length();i++){
            JSONObject d=a.optJSONObject(i);String id=d.optString("id");
            LinearLayout item=card(content);addText(item,d.optString("name","Receiver"),18,TEXT,true);
            addText(item,d.optString("ip")+"  •  "+d.optString("kind")+"  •  "+(d.optBoolean("blocked")?"Blocked":System.currentTimeMillis()-d.optLong("last")<Data.ONLINE_MS?"Online":"Offline"),14,MUTED,false);
            caption(item,"Reserved local file bytes: "+bytes(d.optLong("bytes"))+" / "+(d.optLong("quota")==0?"Unlimited":bytes(d.optLong("quota")))+" • "+(d.optLong("rate")==0?"No file speed limit":d.optLong("rate")+" KiB/s"));
            button(item,d.optBoolean("blocked")?"Allow messaging":"Block messaging",false,()->{data.clientUpdate(id,"blocked",!d.optBoolean("blocked"));render();});
            button(item,"Rename / file quota / rate",false,()->clientEdit(d));
            button(item,"Message this receiver",true,()->{chosen=new JSONArray().put(id);all=false;tab="Messages";render();});
            button(item,"Forget registration",false,()->confirm("Remove receiver?","This invalidates the saved pairing token.",()->{data.remove("clients",id);render();}));
        }
        c=card(content);heading(c,"Registration & groups");
        CheckBox closed=check(c,"Only existing paired receivers (close new pairing)",data.prefs.getBoolean("closed_pairing",false));closed.setOnCheckedChangeListener((v,b)->data.prefs.edit().putBoolean("closed_pairing",b).apply());
        EditText limit=input(c,"Maximum registered receivers (1–300)",String.valueOf(data.prefs.getInt("max_clients",30)),false);
        button(c,"Save registration limit",false,()->{try{int n=Integer.parseInt(value(limit));if(n<1||n>300)throw new Exception();data.prefs.edit().putInt("max_clients",n).apply();toast("Saved");}catch(Exception e){toast("Enter 1–300");}});
        button(c,"Create message group",true,()->choose("Select group members",ids->{LinearLayout l=column();EditText name=input(l,"Group name","",false);new AlertDialog.Builder(this).setTitle("New group").setView(l).setPositiveButton("Save",(d,w)->{data.add("groups",Data.obj("id",UUID.randomUUID().toString(),"name",value(name),"ids",ids),100);render();}).setNegativeButton("Cancel",null).show();}));
        JSONArray groups=data.list("groups");for(int i=0;i<groups.length();i++){JSONObject g=groups.optJSONObject(i);button(c,"Group: "+g.optString("name")+" • "+g.optJSONArray("ids").length()+" receivers",false,()->new AlertDialog.Builder(this).setTitle(g.optString("name")).setItems(new String[]{"Compose message","Delete group"},(d,w)->{if(w==0){chosen=g.optJSONArray("ids");all=false;tab="Messages";render();}else{data.remove("groups",g.optString("id"));render();}}).show());}
    }
    void clientEdit(JSONObject c){
        LinearLayout l=column();l.setPadding(dp(16),0,dp(16),0);EditText name=input(l,"Display name",c.optString("name"),false);EditText quota=input(l,"Local file download limit MB (0 = unlimited)",String.valueOf(c.optLong("quota")/1048576),false);
        EditText rate=input(l,"Local file download throttle KiB/s (0 = unlimited)",String.valueOf(c.optLong("rate")),false);
        new AlertDialog.Builder(this).setTitle("Messaging client").setView(l).setPositiveButton("Save",(d,w)->{try{long n=Long.parseLong(value(quota));long speed=Long.parseLong(value(rate));if(n<0||n>1000000||speed<0||speed>100000)throw new Exception();data.clientUpdate(c.optString("id"),"rate",speed);data.clientUpdate(c.optString("id"),"name",Data.limit(value(name),80));data.clientUpdate(c.optString("id"),"quota",n*1048576);render();}catch(Exception e){toast("Invalid quota");}}).setNegativeButton("Cancel",null).show();
    }
    interface Choice{void accept(JSONArray ids);}
    void choose(String title,Choice cb){
        JSONArray a=data.list("clients");List<String> names=new ArrayList<>(),ids=new ArrayList<>();
        for(int i=0;i<a.length();i++){JSONObject d=a.optJSONObject(i);if(!d.optBoolean("blocked")){names.add(d.optString("name")+" ("+d.optString("ip")+")");ids.add(d.optString("id"));}}
        if(ids.isEmpty()){toast("No eligible paired receivers");return;}
        boolean[] marked=new boolean[ids.size()];new AlertDialog.Builder(this).setTitle(title).setMultiChoiceItems(names.toArray(new String[0]),marked,(d,i,checked)->marked[i]=checked).setPositiveButton("Apply",(d,w)->{JSONArray out=new JSONArray();for(int i=0;i<marked.length;i++)if(marked[i])out.put(ids.get(i));cb.accept(out);}).setNegativeButton("Cancel",null).show();
    }
    void messages(){
        LinearLayout c=card(content);heading(c,"Notification composer");caption(c,"Messages are delivered to opted-in receivers. Offline recipients receive queued messages after reconnecting.");
        recipientsLabel=txt(recipientDescription(),15,GREEN,true);c.addView(recipientsLabel);
        button(c,"All registered receivers",false,()->{all=true;chosen=null;recipientsLabel.setText(recipientDescription());});
        button(c,"Select individual / group recipients",false,()->choose("Select recipients",ids->{all=false;chosen=ids;recipientsLabel.setText(recipientDescription());}));
        draftTitle=input(c,"Notification title","Network announcement",false);
        draftBody=input(c,"Message","",true);draftUrl=input(c,"Optional HTTP(S) link","",false);
        Spinner priority=spin(c,"Priority",new String[]{"normal","high","urgent"});
        CheckBox sound=check(c,"Play supported notification sound",true);
        attachedLabel=txt(attachment==null?"No attachment":attachment.optString("name"),14,MUTED,false);c.addView(attachedLabel);
        button(c,"Attach file or image (up to 10 MB)",false,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK_FILE);});
        button(c,"Remove attachment",false,()->{attachment=null;attachedLabel.setText("No attachment");});
        button(c,"Save title and message template",false,()->{data.add("templates",Data.obj("id",UUID.randomUUID().toString(),"title",value(draftTitle),"body",value(draftBody)),100);toast("Template saved");});
        button(c,"Choose saved template",false,()->{JSONArray a=data.list("templates");if(a.length()==0){toast("No templates");return;}String[] labels=new String[a.length()];for(int i=0;i<a.length();i++)labels[i]=a.optJSONObject(i).optString("title");new AlertDialog.Builder(this).setTitle("Templates").setItems(labels,(d,i)->{JSONObject t=a.optJSONObject(i);draftTitle.setText(t.optString("title"));draftBody.setText(t.optString("body"));}).show();});
        scheduleLabel=txt("Send now",14,MUTED,true);c.addView(scheduleLabel);
        button(c,"Choose scheduled date and time",false,this::pickDate);
        button(c,"Clear schedule — send now",false,()->{scheduled=0;scheduleLabel.setText("Send now");});
        EditText recurring=input(c,"Repeat every N minutes (0 = once)","0",false);
        button(c,"Send / schedule notification",true,()->{
            String title=value(draftTitle),body=value(draftBody),url=value(draftUrl);JSONArray ids=all?data.recipients():chosen;
            if(title.isEmpty()||body.isEmpty()&&attachment==null&&url.isEmpty()){toast("Enter title and message or attachment");return;}
            if(!url.isEmpty()&&Data.safeUrl(url).isEmpty()){toast("Use an http:// or https:// link");return;}
            if(ids==null||ids.length()==0){toast("Select at least one paired receiver");return;}
            try{long repeat=Long.parseLong(value(recurring));if(repeat<0||repeat>525600)throw new Exception();
                if(scheduled>0||repeat>0){
                    long due=scheduled>0?scheduled:System.currentTimeMillis();
                    if(due<System.currentTimeMillis()-60000){toast("Choose a future time");return;}
                    JSONObject s=Data.obj("id",UUID.randomUUID().toString(),"title",title,"body",body,"priority",selected(priority),"sound",sound.isChecked(),"url",Data.safeUrl(url),"ids",ids,"all",all,"due",due,"repeat",repeat,"enabled",true);
                    if(attachment!=null)Data.put(s,"file",Data.copy(attachment));data.add("schedules",s,200);cmd(HotspotService.START);toast("Scheduled while monitor runs");
                }else{JSONObject m=data.send(title,body,selected(priority),sound.isChecked(),url,attachment,ids);toast(m.optJSONObject("receipts").length()+" queued");}
                scheduled=0;attachment=null;render();
            }catch(Exception e){toast("Invalid repeat interval");}
        });
        c=card(content);heading(c,"Scheduled messages");JSONArray schedules=data.list("schedules");if(schedules.length()==0)caption(c,"No scheduled messages.");
        for(int i=0;i<schedules.length();i++){JSONObject s=schedules.optJSONObject(i);addText(c,s.optString("title")+" • "+date(s.optLong("due"))+(s.optLong("repeat")>0?" • every "+s.optLong("repeat")+" min":""),14,TEXT,true);button(c,"Cancel schedule",false,()->{data.remove("schedules",s.optString("id"));render();});}
        c=card(content);heading(c,"Notification history");button(c,"Refresh delivery receipts",false,this::render);
        JSONArray history=data.list("messages");
        if(history.length()==0)caption(c,"No sent messages.");
        for(int i=history.length()-1;i>=Math.max(0,history.length()-50);i--){JSONObject m=history.optJSONObject(i),r=m.optJSONObject("receipts");int queued=0,delivered=0,read=0;if(r!=null){Iterator<String> keys=r.keys();while(keys.hasNext()){String v=r.optString(keys.next());if("read".equals(v))read++;else if("delivered".equals(v))delivered++;else queued++;}}
            addText(c,m.optString("title"),16,TEXT,true);caption(c,date(m.optLong("time"))+" • "+queued+" queued / "+delivered+" delivered / "+read+" acknowledged");button(c,"View recipients & message",false,()->{StringBuilder b=new StringBuilder(m.optString("body")).append("\n\n");if(r!=null){Iterator<String> k=r.keys();while(k.hasNext()){String id=k.next();JSONObject d=data.get("clients",id);b.append(d==null?id:d.optString("name")).append(": ").append(r.optString(id)).append("\n");}}alert(m.optString("title"),b.toString());});
        }
        c=card(content);heading(c,"Receiver replies");JSONArray replies=data.list("replies");for(int i=replies.length()-1;i>=Math.max(0,replies.length()-40);i--){JSONObject r=replies.optJSONObject(i),d=data.get("clients",r.optString("client"));addText(c,(d==null?"Former receiver":d.optString("name"))+" • "+date(r.optLong("time")),14,GREEN,true);addText(c,r.optString("body"),15,TEXT,false);gap(c,12);}
    }
    String recipientDescription(){return all?"All registered receivers ("+data.recipients().length()+")":(chosen==null?0:chosen.length())+" selected receivers";}
    void pickDate(){
        Calendar cal=Calendar.getInstance();new DatePickerDialog(this,(v,y,m,d)->new TimePickerDialog(this,(t,h,min)->{cal.set(y,m,d,h,min,0);cal.set(Calendar.MILLISECOND,0);scheduled=cal.getTimeInMillis();scheduleLabel.setText(date(scheduled));},cal.get(Calendar.HOUR_OF_DAY),cal.get(Calendar.MINUTE),true).show(),cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)).show();
    }
    void receiver(){
        LinearLayout c=card(content);heading(c,"Native receiver mode");caption(c,"Join the host on the same trusted Wi-Fi/hotspot. Requires notification permission for system notifications. Browser users can open the host URL instead.");
        live=txt("",15,GREEN,true);c.addView(live);
        EditText host=input(c,"Host private IPv4",data.prefs.getString("receiver_host",""),false);
        EditText code=input(c,"Host pairing code","",false);code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText name=input(c,"Receiver name",android.os.Build.MODEL,false);
        button(c,"Pair & start receiving",true,()->{String h=value(host),p=value(code),n=value(name);if(!NetworkTools.validPrivate(h)||p.isEmpty()){toast("Enter a valid private IPv4 and code");return;}confirm("Join host?","Your display name and local IP will be shared. Messages use local HTTP, not end-to-end encryption.",()->runWork(()->{new ReceiverClient(this).join(h,p,n);},()->{code.setText("");cmd(HotspotService.RECEIVER_ON);toast("Pairing successful");}));});
        button(c,"Resume existing pairing",false,()->{if(data.prefs.getString("receiver_token","").isEmpty()){toast("Pair first");return;}cmd(HotspotService.RECEIVER_ON);});
        button(c,"Stop notifications",false,()->cmd(HotspotService.RECEIVER_OFF));
        button(c,"Forget pairing on this device",false,()->confirm("Forget pairing?","Stops polling and clears the stored client credentials; the host may still have its registration.",()->{cmd(HotspotService.RECEIVER_OFF);data.prefs.edit().remove("receiver_id").remove("receiver_token").remove("receiver_host").apply();render();}));
        button(c,"Allow native notifications",false,this::permissions);
        c=card(content);heading(c,"Reply to administrator");EditText reply=input(c,"Reply","",true);button(c,"Send reply",true,()->{String r=value(reply);if(r.isEmpty())return;runWork(()->new ReceiverClient(this).reply(r),()->{reply.setText("");toast("Reply delivered");});});
        c=card(content);heading(c,"Receiver inbox");button(c,"Refresh inbox",false,this::render);
        JSONArray inbox=data.list("inbox");if(inbox.length()==0)caption(c,"No messages received.");
        for(int i=inbox.length()-1;i>=Math.max(0,inbox.length()-80);i--){
            JSONObject m=inbox.optJSONObject(i);LinearLayout item=card(content);addText(item,m.optString("title"),19,TEXT,true);caption(item,date(m.optLong("time"))+" • "+m.optString("priority"));addText(item,m.optString("body"),15,TEXT,false);
            String url=Data.safeUrl(m.optString("url"));if(!url.isEmpty())button(item,"Open shared link",false,()->confirm("Open external link?",url,()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("No browser");}}));
            JSONObject f=m.optJSONObject("file");if(f!=null)button(item,"Save "+f.optString("name")+" ("+bytes(f.optLong("size"))+")",false,()->{downloadId=m.optString("id");Intent in=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,f.optString("name","geo-file"));startActivityForResult(in,SAVE_FILE);});
            button(item,m.optBoolean("ack")?"Acknowledged":"Acknowledge",false,()->runWork(()->{new ReceiverClient(this).receipt(m.optString("id"),"read");data.update("inbox",m.optString("id"),"ack",true);},this::render));
        }
    }
    String[] conditions={"Battery at or below %","Battery temperature at or above °C","Charger connected","Charger disconnected","No paired clients for minutes","Daily time (HH:mm)","Paired clients at or above","Device traffic above Mbps"};
    void automation(){
        LinearLayout c=card(content);heading(c,"Automation engine");caption(c,"Rules run approximately every 3 seconds while the foreground monitor is active. Actions only control Geo's local-only hotspot, pairing code, and notifications. Android may pause background execution.");
        Spinner cond=spin(c,"Condition",conditions);EditText val=input(c,"Threshold / HH:mm (not needed for charger)","20",false);
        Spinner op=spin(c,"Combine conditions",new String[]{"NONE","AND","OR"});Spinner cond2=spin(c,"Second condition",conditions);EditText val2=input(c,"Second threshold","43",false);
        Spinner action=spin(c,"Action",new String[]{"Start local hotspot","Stop local hotspot","Warn then stop local hotspot","Rotate pairing code","Broadcast message","Notify host"});
        EditText message=input(c,"Optional automation message","Automation condition met.",true);
        EditText cooldown=input(c,"Minimum cooldown (minutes)","1",false);
        button(c,"Add rule",true,()->{
            try{long cool=Long.parseLong(value(cooldown));if(cool<1||cool>525600)throw new Exception();if(!validCondition(selected(cond),value(val))||(!selected(op).equals("NONE")&&!validCondition(selected(cond2),value(val2))))throw new Exception();
                data.add("rules",Data.obj("id",UUID.randomUUID().toString(),"condition",selected(cond),"value",value(val),"operator",selected(op),"condition2",selected(cond2),"value2",value(val2),"action",selected(action),"message",value(message),"cooldown",cool,"enabled",true),500);cmd(HotspotService.START);render();
            }catch(Exception e){toast("Invalid condition, threshold or cooldown");}
        });
        c=card(content);heading(c,"Saved rules");JSONArray rules=data.list("rules");
        for(int i=0;i<rules.length();i++){JSONObject r=rules.optJSONObject(i);String desc=r.optString("condition")+" "+r.optString("value");if(!"NONE".equals(r.optString("operator")))desc+=" "+r.optString("operator")+" "+r.optString("condition2")+" "+r.optString("value2");addText(c,desc+" → "+r.optString("action"),15,TEXT,true);CheckBox enabled=check(c,"Enabled • cooldown "+r.optLong("cooldown")+"m",r.optBoolean("enabled",true));enabled.setOnCheckedChangeListener((v,b)->{data.update("rules",r.optString("id"),"enabled",b);if(b)data.update("rules",r.optString("id"),"latched",false);});button(c,"Delete rule",false,()->{data.remove("rules",r.optString("id"));render();});gap(c,10);}
        if(rules.length()==0)caption(c,"No rules configured.");
        c=card(content);heading(c,"Battery & temperature guard");CheckBox protection=check(c,"Enable app local hotspot protection",data.prefs.getBoolean("protection",false));EditText battery=input(c,"Stop at battery %",String.valueOf(data.prefs.getInt("battery_limit",20)),false);EditText temp=input(c,"Stop at battery temperature °C",String.valueOf(data.prefs.getInt("temp_limit",43)),false);
        button(c,"Save protection",true,()->{try{int b=Integer.parseInt(value(battery)),t=Integer.parseInt(value(temp));if(b<5||b>95||t<30||t>60)throw new Exception();data.prefs.edit().putBoolean("protection",protection.isChecked()).putInt("battery_limit",b).putInt("temp_limit",t).apply();toast("Saved");}catch(Exception e){toast("Battery 5–95%, temperature 30–60°C");}});
    }
    boolean validCondition(String c,String v){if(c.startsWith("Charger"))return true;if(c.startsWith("Daily"))return v.matches("([01][0-9]|2[0-3]):[0-5][0-9]");try{if(c.contains("temperature")||c.contains("Mbps"))return Double.isFinite(Double.parseDouble(v))&&Double.parseDouble(v)>=0;return Long.parseLong(v)>=0&&Long.parseLong(v)<=1000000;}catch(Exception e){return false;}}
    void traffic(){
        LinearLayout c=card(content);heading(c,"Live device-wide traffic");live=txt("",20,GREEN,true);c.addView(live);caption(c,"TrafficStats counts total traffic on this Android device, not client traffic or internet speed tests. Unsupported counters show unavailable.");
        button(c,"Start background sampling",true,()->cmd(HotspotService.START));button(c,"Refresh history chart",false,this::render);
        JSONArray records=data.list("history");TrafficGraph g=new TrafficGraph(records);c.addView(g,new LinearLayout.LayoutParams(-1,dp(170)));caption(c,"Recent minute samples • green download, blue upload. Mbps.");
        Spinner window=spin(c,"Summary window",new String[]{"1 hour","24 hours","7 days","30 days"});TextView summary=txt("",15,TEXT,true);c.addView(summary);
        window.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> p){}public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){long[] hours={1,24,168,720};double rx=0,tx=0;int count=0;long cutoff=System.currentTimeMillis()-hours[pos]*3600000L;if(pos<2){for(int i=0;i<records.length();i++){JSONObject o=records.optJSONObject(i);if(o.has("rxMbps")&&o.optLong("time")>=cutoff){rx+=o.optDouble("rxMbps");tx+=o.optDouble("txMbps");count++;}}}else{JSONArray rollup=data.list("traffic_hours");for(int i=0;i<rollup.length();i++){JSONObject o=rollup.optJSONObject(i);if(o.optLong("time")+3600000L>=cutoff){rx+=o.optDouble("rxSum");tx+=o.optDouble("txSum");count+=(int)o.optLong("count");}}}summary.setText(count==0?"No samples":String.format(Locale.US,"%d samples • avg ↓ %.2f Mbps ↑ %.2f Mbps",count,rx/count,tx/count));}});
        c=card(content);heading(c,"Network diagnostics");EditText host=input(c,"DNS / TCP test host","example.com",false);TextView result=txt("",14,TEXT,false);c.addView(result);
        button(c,"Run DNS & TCP latency test",true,()->{String h=value(host);if(!h.matches("[A-Za-z0-9.:-]{1,253}")){toast("Enter a host or IP");return;}result.setText("Testing…");worker.execute(()->{String r=NetworkTools.diagnostics(this,h);runOnUiThread(()->result.setText(r));});});
        button(c,"Inspect cached channel counts",false,()->alert("Wi-Fi channels",NetworkTools.channels(this)));
        c=card(content);heading(c,"Diagnostic events");for(int i=records.length()-1;i>=Math.max(0,records.length()-20);i--){JSONObject r=records.optJSONObject(i);caption(c,date(r.optLong("time"))+" • "+r.optString("event"));}
        button(c,"Export traffic / event CSV",false,()->export("geo-traffic.csv","text/csv",csvHistory()));
    }
    class TrafficGraph extends View{
        final JSONArray a;final Paint paint=new Paint(3);
        TrafficGraph(JSONArray a){super(MainActivity.this);this.a=a;}
        protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();List<JSONObject> samples=new ArrayList<>();for(int i=Math.max(0,a.length()-100);i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o.has("rxMbps"))samples.add(o);}double max=1;for(JSONObject o:samples)max=Math.max(max,Math.max(o.optDouble("rxMbps"),o.optDouble("txMbps")));paint.setColor(0xff294359);paint.setStrokeWidth(1);for(int k=0;k<5;k++)c.drawLine(0,k*h/5,w,k*h/5,paint);if(samples.size()<2){paint.setColor(MUTED);paint.setTextSize(dp(14));c.drawText("Collecting samples…",dp(12),h/2,paint);return;}for(String key:new String[]{"rxMbps","txMbps"}){paint.setColor(key.startsWith("rx")?GREEN:BLUE);paint.setStrokeWidth(dp(2));for(int i=1;i<samples.size();i++)c.drawLine((i-1)*w/(samples.size()-1),(float)(h-(samples.get(i-1).optDouble(key)/max)*h*.9),i*w/(samples.size()-1),(float)(h-(samples.get(i).optDouble(key)/max)*h*.9),paint);}}
    }
    void settings(){
        LinearLayout c=card(content);heading(c,"Hotspot access capabilities");
        boolean privileged=Build.VERSION.SDK_INT>=36&&checkSelfPermission("android.permission.TETHER_PRIVILEGED")==PackageManager.PERMISSION_GRANTED;
        addText(c,"Android "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT,16,TEXT,true);
        caption(c,"Local-only hotspot: "+(getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI)?"available subject to OS and permissions":"unavailable")+"\nInternet hotspot: system Settings\nPrivileged Android 16 tethering: "+(privileged?"permission granted":"restricted"));
        button(c,"Open internet hotspot settings",true,this::tetherSettings);
        Button start=button(c,"Start privileged tether request",false,()->cmd(HotspotService.TETHER_ON));start.setEnabled(privileged);
        Button stop=button(c,"Stop privileged tether request",false,()->cmd(HotspotService.TETHER_OFF));stop.setEnabled(privileged);
        button(c,"Check Shizuku / root indicators",false,()->worker.execute(()->{StringBuilder b=new StringBuilder();try{getPackageManager().getPackageInfo("moe.shizuku.privileged.api",0);b.append("Shizuku installed; no privileged binder bridge is included.\n");}catch(Exception e){b.append("Shizuku not visible/installed.\n");}boolean su=false;for(String path:new String[]{"/system/bin/su","/system/xbin/su","/sbin/su","/data/local/bin/su"})su|=new File(path).exists();b.append(su?"su binary indicator detected. Not proof of root permission.":"No common su binary visible.");b.append("\nNo root commands executed. Carrier, firmware and privileges determine available controls.");runOnUiThread(()->alert("Capability indicators",b.toString()));}));
        caption(c,"Unavailable: replace the Android hotspot system service, network-level device blocking, MAC allowlist, per-device internet bandwidth/data enforcement, automatic password/band changes, DNS/firewall control and captive login portal. Those require a verified OEM/system/root adapter; no misleading simulated controls.");
        c=card(content);heading(c,"Hotspot profile vault");caption(c,"Save desired SSID, password, band, DNS and client limit as local profiles, then apply supported settings in Android manually. Password rotation reminder can be made with a daily automation notification.");
        EditText name=input(c,"Profile name","Home",false),ssid=input(c,"SSID","Geo_Hotspot",false),pw=input(c,"Password",NetworkTools.password(),false);
        Spinner band=spin(c,"Preferred band",new String[]{"2.4 GHz","5 GHz","6 GHz (if supported)","Auto"});EditText dns=input(c,"Preferred DNS (reference only)","",false),max=input(c,"Preferred connection limit","8",false);
        button(c,"Save profile",true,()->{data.add("profiles",Data.obj("id",UUID.randomUUID().toString(),"name",value(name),"ssid",value(ssid),"password",value(pw),"band",selected(band),"dns",value(dns),"max",value(max)),100);data.prefs.edit().putString("profile_ssid",value(ssid)).apply();render();});
        button(c,"Generate a secure password",false,()->pw.setText(NetworkTools.password()));
        JSONArray profiles=data.list("profiles");for(int i=0;i<profiles.length();i++){JSONObject p=profiles.optJSONObject(i);button(c,p.optString("name")+" • "+p.optString("band"),false,()->new AlertDialog.Builder(this).setTitle(p.optString("name")).setMessage("SSID: "+p.optString("ssid")+"\nBand: "+p.optString("band")+"\nDNS: "+p.optString("dns")+"\nMax clients: "+p.optString("max")+"\nApply manually in Android settings.").setPositiveButton("Show QR",(d,w)->qrDialog("Saved profile",p.optString("ssid"),p.optString("password"),NetworkTools.wifiQr(p.optString("ssid"),p.optString("password"),"WPA"))).setNeutralButton("Remove",(d,w)->{data.remove("profiles",p.optString("id"));render();}).setNegativeButton("Close",null).show());}
        button(c,"Open Android private DNS settings",false,()->{try{startActivity(new Intent("android.settings.PRIVATE_DNS_SETTINGS"));}catch(Exception e){startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));}});
        c=card(content);heading(c,"Host messaging security");
        CheckBox welcome=check(c,"Send welcome message to newly paired receivers",data.prefs.getBoolean("welcome",true));
        EditText welcomeText=input(c,"Welcome text",data.prefs.getString("welcome_text","You are connected to the local messaging network."),true);
        CheckBox boot=check(c,"Show restart reminder after device boot",data.prefs.getBoolean("boot_reminder",false));
        CheckBox restore=check(c,"Attempt automatic monitor and rules restore at boot (OS dependent)",data.prefs.getBoolean("boot_restore",false));
        button(c,"Save preferences",true,()->{data.prefs.edit().putBoolean("welcome",welcome.isChecked()).putString("welcome_text",Data.limit(value(welcomeText),8000)).putBoolean("boot_reminder",boot.isChecked()).putBoolean("boot_restore",restore.isChecked()).apply();toast("Saved");});
        button(c,"Rotate pairing code",false,()->confirm("Generate new pairing code?","Existing registered clients keep their tokens. New pairing requires the new code.",()->{data.prefs.edit().putString("pair",Data.token()).apply();toast("Pairing code rotated");}));
        button(c,"Notification sounds / channel settings",false,()->{Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());startActivity(i);});
        button(c,"App battery settings",false,()->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
        c=card(content);heading(c,"Data & reports");caption(c,"Exports omit pairing tokens, profile passwords and private file paths. Local messages and replies may contain private content; share only with intended recipients.");
        button(c,"Export local JSON report",true,()->export("geo-hotspot-report.json","application/json",report().toString()));
        button(c,"Export traffic CSV",false,()->export("geo-traffic.csv","text/csv",csvHistory()));
        button(c,"Clear notification history, inbox and replies",false,()->confirm("Clear local messages?","Deletes message records and receipt history. Saved shared files are not deleted.",()->{data.clear("messages");data.clear("inbox");data.clear("replies");render();}));
        c=card(content);heading(c,"About");caption(c,"Geo WiFi Hotspot Manager v1.0.0 · Native Java 17 · API 26+ · No cloud account required. Foreground monitor may stop if Android or the user terminates it. No hidden accessibility automation.");
    }
    JSONObject report(){
        JSONObject report=new JSONObject();
        for(String kind:new String[]{"clients","messages","inbox","replies","rules","schedules","history","templates","groups","profiles","traffic_hours"}){
            JSONArray a=data.list(kind);for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);o.remove("token");o.remove("password");JSONObject f=o.optJSONObject("file");if(f!=null)f.remove("path");}
            Data.put(report,kind,a);
        }return report;
    }
    String csvHistory(){StringBuilder b=new StringBuilder("time,rx_mbps,tx_mbps,rx_bytes,tx_bytes,battery,event\n");JSONArray a=data.list("history");for(int i=0;i<a.length();i++){JSONObject r=a.optJSONObject(i);b.append(Data.csv(date(r.optLong("time")))).append(',').append(r.optString("rxMbps")).append(',').append(r.optString("txMbps")).append(',').append(r.optString("rxBytes")).append(',').append(r.optString("txBytes")).append(',').append(r.optString("battery")).append(',').append(Data.csv(r.optString("event"))).append('\n');}return b.toString();}
    static String date(long ms){return new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.getDefault()).format(new Date(ms));}
    void export(String filename,String mime,String text){exportContent=text;startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).putExtra(Intent.EXTRA_TITLE,filename),EXPORT);}
    interface Work{void run()throws Exception;}
    void runWork(Work job,Runnable done){worker.execute(()->{try{job.run();runOnUiThread(()->{if(!dead)done.run();});}catch(Exception e){runOnUiThread(()->{if(!dead)alert("Operation failed",Data.limit(e.getMessage(),400));});}});}
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);if(result!=RESULT_OK||intent==null||intent.getData()==null)return;Uri uri=intent.getData();
        if(request==PICK_FILE){
            final JSONObject[] out=new JSONObject[1];runWork(()->{
                String name="attachment";try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);}catch(Exception ignored){}
                name=Data.limit(name.replaceAll("[\\\\/\\p{Cntrl}]","_"),100);
                File dir=new File(getFilesDir(),"shared");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create private directory");
                File target=new File(dir,UUID.randomUUID().toString());long size=0;
                try(InputStream in=getContentResolver().openInputStream(uri);OutputStream o=new FileOutputStream(target)){if(in==null)throw new IOException("Unable to open attachment");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){size+=n;if(size>10*1024*1024)throw new IOException("Attachment exceeds 10 MB");o.write(b,0,n);}}catch(Exception e){target.delete();throw e;}
                out[0]=Data.obj("name",name,"path",target.getAbsolutePath(),"size",size,"mime",String.valueOf(getContentResolver().getType(uri)));
            },()->{attachment=out[0];if(attachedLabel!=null)attachedLabel.setText(attachment.optString("name"));toast("Attached");});
        }else if(request==EXPORT){String text=exportContent;runWork(()->{try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Cannot open destination");out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));}},()->toast("Report exported"));}
        else if(request==SAVE_FILE){String id=downloadId;runWork(()->{byte[] bytes=new ReceiverClient(this).file(id);try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Cannot open destination");out.write(bytes);}},()->toast("File saved"));}
    }
}
