package com.geo.geoflow;

import android.app.Activity;
import android.app.Dialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import static com.geo.geoflow.Ui.*;
import static com.geo.geoflow.Routine.*;

public final class MainActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Ui ui;
    private Store store;
    private ArrayList<Routine> routines;
    private Routine current;
    private LinearLayout page, body, footer;
    private ScrollView scroll;
    private Dialog dialog;
    private TextView connection;
    private boolean connected;
    private final EditHistory history=new EditHistory();
    private String exportId,search="";
    private static final int EXPORT=310,IMPORT=311;
    private String previousStatus="";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable check=new Runnable(){
        @Override public void run(){
            if(connected!=(FlowService.instance!=null))updateConnection();
            if(dialog==null && !store.status().equals(previousStatus))render(true);
            handler.postDelayed(this,750);
        }
    };

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        ui=new Ui(this); store=new Store(this);
        routines=store.routines();
        if(b!=null){
            current=find(b.getString("id"));exportId=b.getString("export");
            search=b.getString("search","");
        }
        render(false);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        if(current!=null)b.putString("id",current.id);
        b.putString("export",exportId);b.putString("search",search);
        super.onSaveInstanceState(b);
    }
    @Override protected void onResume(){
        super.onResume();
        Store.Pick p=store.popPick();
        if(p!=null && p.valid(find(p.id))){
            if(current!=find(p.id))history.clear();
            current=find(p.id);render(false);
            if(p.batch)review(p);else editStep(p.steps.get(0),p.index,p.insert);
        }else{
            if(p!=null)toast("Nagbago ang routine. Piliin muli ang lokasyon.");
            if(dialog==null)render(true);
        }
        updateConnection();handler.post(check);
    }
    @Override protected void onPause(){handler.removeCallbacks(check);super.onPause();}
    @Override protected void onDestroy(){dismiss();worker.shutdownNow();super.onDestroy();}
    @Override public void onBackPressed(){
        if(current!=null){current=null;render(false);}else super.onBackPressed();
    }
    private Routine find(String id){for(Routine r:routines)if(r.id.equals(id))return r;return null;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void dismiss(){if(dialog!=null)dialog.dismiss();dialog=null;}
    private void save(){store.save(routines);dismiss();render(true);}
    private void change(boolean undo){
        Routine next=history.change(current,undo);
        if(next==current)return;
        routines.set(routines.indexOf(current),next);current=next;save();
    }
    private void select(Routine r){
        dismiss();history.clear();current=r;render(false);
    }
    private void addRoutine(Routine r){
        history.clear();search="";
        routines.add(0,r);current=r;store.save(routines);dismiss();render(false);
    }
    private void updateConnection(){
        connected=FlowService.instance!=null;
        if(connection!=null){
            connection.setText(connected?"●  Ready":"○  I-enable");
            connection.setTextColor(connected?MINT:CORAL);
            connection.setContentDescription(connected?"Aktibo ang Accessibility. Mga setting":"I-enable ang Accessibility");
        }
    }
    private void render(boolean preserve){
        previousStatus=store.status();
        int old=preserve && scroll!=null?scroll.getScrollY():0;
        page=ui.col();page.setBackgroundColor(INK);
        if(Build.VERSION.SDK_INT>=30)ui.inset(page);
        LinearLayout header=ui.row();ui.pad(header,19,10);
        if(current==null){
            ImageView mark=new ImageView(this);
            mark.setImageResource(R.drawable.mark);
            mark.setScaleType(ImageView.ScaleType.CENTER_CROP);
            mark.setBackground(ui.shape(TILE,13,0));header.addView(mark,ui.dp(42),ui.dp(42));
        }else{
            View back=ui.symbol("BACK",TEXT);
            back.setContentDescription("Lahat ng routine");
            ui.click(back,TILE,14,0,()->{current=null;render(false);});
            header.addView(back,ui.dp(46),ui.dp(46));
        }
        ui.grow(header,ui.txt(current==null?"GeoFlow":"Editor",21,TEXT,true),11);
        connection=ui.btn("",TILE,MINT,this::setup);
        connection.setTextSize(13);connection.setMinHeight(ui.dp(44));ui.pad(connection,13,10);
        header.addView(connection);updateConnection();
        ui.put(page,header,0);
        scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);
        body=ui.col();body.setPadding(ui.dp(19),ui.dp(7),ui.dp(19),ui.dp(24));
        scroll.addView(body,new ScrollView.LayoutParams(MATCH,WRAP));
        page.addView(scroll,new LinearLayout.LayoutParams(MATCH,0,1));
        footer=ui.col();ui.pad(footer,19,13);ui.put(page,footer,0);
        if(current==null)home();else editor();
        FrameLayout frame=new FrameLayout(this);
        int width=Math.min(getResources().getDisplayMetrics().widthPixels,ui.dp(680));
        frame.addView(page,new FrameLayout.LayoutParams(width,MATCH,Gravity.CENTER_HORIZONTAL));
        setContentView(frame);
        if(preserve)scroll.post(()->scroll.scrollTo(0,old));
        else{
            body.setAlpha(.35f);body.setTranslationY(ui.dp(10));
            body.animate().alpha(1).translationY(0).setDuration(210).start();
        }
    }
    private void home(){
        LinearLayout hero=ui.row();ui.pad(hero,18,20);
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff1c3b3f,0xff142934,0xff162236});
        bg.setCornerRadius(ui.dp(24));bg.setStroke(ui.dp(1),0xff295052);hero.setBackground(bg);
        LinearLayout copy=ui.col();
        ui.put(copy,ui.kicker("QUICK START",MINT),0);
        ui.put(copy,ui.txt("Tap at swipe",24,TEXT,true),8);
        ui.put(copy,ui.txt("Subukan muna sa practice screen.",14,SUB,false),7);
        TextView tryIt=ui.primary("Buksan ang demo",this::demo);
        tryIt.setTextSize(14);ui.put(copy,tryIt,15);ui.grow(hero,copy,0);
        ui.gap(hero,8);hero.addView(ui.art(),ui.dp(86),ui.dp(82));
        ui.put(body,hero,0);
        LinearLayout utilities=ui.row();
        ui.grow(utilities,ui.alt("Kasaysayan",this::showHistory),0);
        ui.grow(utilities,ui.alt("Backup",this::backup),8);
        ui.put(body,utilities,12);
        ui.put(body,entry("PLAY",MINT,"Social Automation","Reels, Shorts, gallery video at Messenger",()->
                startActivity(new Intent(this,SocialActivity.class))),12);
        LinearLayout section=ui.row();
        ui.grow(section,ui.txt("Mga routine",21,TEXT,true),0);
        TextView templates=ui.btn("Mga sample",INK,MINT,this::templates);
        templates.setTextSize(14);section.addView(templates);ui.put(body,section,13);
        if(!routines.isEmpty()){
            EditText query=ui.field("Hanapin ang routine o app",search,false,false);
            ui.put(body,query,6);
            LinearLayout results=ui.col();ui.put(body,results,3);
            query.addTextChangedListener(new TextWatcher(){
                @Override public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                @Override public void onTextChanged(CharSequence s,int a,int b,int c){}
                @Override public void afterTextChanged(Editable e){search=e.toString();listRoutines(results);}
            });
            listRoutines(results);
        }else ui.put(body,ui.txt("Gumawa ng routine o magsimula sa isang sample.",15,SUB,false),12);
        String last=store.status();
        if(!last.isEmpty()){
            ui.put(body,ui.kicker("HULING RESULTA",SUB),23);
            ui.put(body,ui.txt(last,14,TEXT,false),8);
        }
        ui.put(body,ui.btn("Gabay at privacy",INK,SUB,this::setup),14);
        ui.put(footer,ui.primary("＋   Bagong routine",()->nameRoutine(null)),0);
    }
    private void listRoutines(LinearLayout results){
        results.removeAllViews();
        String q=search.toLowerCase(Locale.ROOT).trim();
        ArrayList<Routine> sorted=new ArrayList<>(routines);
        sorted.sort((a,b)->Boolean.compare(b.pinned,a.pinned));
        for(Routine r:sorted){
            boolean match=r.name.toLowerCase(Locale.ROOT).contains(q);
            if(!match)for(Step st:r.steps)if(st.kind==Kind.OPEN &&
                    (st.label+" "+st.pkg).toLowerCase(Locale.ROOT).contains(q)){match=true;break;}
            if(!match)continue;
            boolean local=!r.steps.isEmpty() && PRACTICE.equals(r.steps.get(0).pkg);
            String sub=r.steps.isEmpty()?"Draft":r.steps.size()+" hakbang   ·   "+r.rounds+"×   ·   ≈ "+clock(r.estimate());
            ui.put(results,entry(local?"TAP":"OPEN",local?CORAL:BLUE,(r.pinned?"★   ":"")+r.name,sub,()->select(r)),9);
        }
        if(results.getChildCount()==0)ui.put(results,ui.txt("Walang tugma. Subukan ang ibang pangalan.",14,SUB,false),14);
    }
    private LinearLayout entry(String icon,int accent,String title,String sub,Runnable listener){
        LinearLayout tile=ui.row();ui.pad(tile,13,15);ui.click(tile,CARD,19,LINE,listener);
        tile.addView(ui.symbol(icon,accent),ui.dp(42),ui.dp(42));
        LinearLayout labels=ui.col();
        ui.put(labels,ui.txt(title,16,TEXT,true),0);
        if(!sub.isEmpty())ui.put(labels,ui.txt(sub,13,SUB,false),5);
        ui.grow(tile,labels,12);
        View arrow=ui.symbol("NEXT",SUB);arrow.setBackground(null);
        tile.addView(arrow,ui.dp(29),ui.dp(29));return tile;
    }
    private void demo(){
        for(Routine r:routines)if(r.name.equals("Subukan ang mga gesture") && r.steps.size()==3
                && PRACTICE.equals(r.steps.get(0).pkg) && r.steps.get(1).kind==Kind.TAP
                && r.steps.get(2).kind==Kind.SWIPE){select(r);return;}
        addRoutine(Routine.demo());
    }
    private void templates(){
        LinearLayout box=sheet("Mga sample","Magdagdag ng bagong kopya para ma-edit mo ang bawat hakbang.");
        ui.put(box,entry("TAP",CORAL,"Practice","Tap at swipe sa demo",()->addRoutine(Routine.demo())),16);
        ui.put(box,entry("PAUSE",CORAL,"Pagsasanay","Double tap, Resume at dalawang swipe",()->addRoutine(Routine.rehearsal())),9);
        ui.put(box,entry("TEXT",BLUE,"Teksto","Piliin ang field sa Practice at pindutin ang Resume",()->addRoutine(Routine.textDemo())),9);
        ui.put(box,entry("SWIPE",BLUE,"Facebook","Dalawang swipe pataas",()->addRoutine(Routine.facebook(false))),9);
        ui.put(box,entry("SWIPE",MINT,"Facebook Lite","Dalawang swipe pataas",()->addRoutine(Routine.facebook(true))),9);
        cancel(box);
    }
    private void editor(){
        LinearLayout title=ui.row();
        ui.grow(title,ui.txt(current.name,25,TEXT,true),0);ui.gap(title,8);
        TextView more=ui.alt("•••",this::options);more.setContentDescription("Mga opsyon para sa routine");
        title.addView(more);ui.put(body,title,2);
        LinearLayout settings=ui.row();
        ui.grow(settings,ui.btn("Ulit   "+current.rounds+"×",TILE,MINT,this::timing),0);
        ui.grow(settings,ui.btn("Simula   "+current.startSeconds+" s",TILE,MINT,this::timing),9);
        ui.put(body,settings,15);
        if(!current.steps.isEmpty()){
            LinearLayout tools=ui.row();
            ui.grow(tools,ui.btn("Preview",TILE,BLUE,this::preview),0);
            if(current.steps.size()<MAX_STEPS)
                ui.grow(tools,ui.btn("Sunod-sunod",TILE,MINT,this::plan),8);
            ui.put(body,tools,9);
        }
        LinearLayout sub=ui.row();
        ui.grow(sub,ui.kicker(current.steps.size()+" HAKBANG"+(current.steps.isEmpty()?"":"    /    ≈ "+clock(current.estimate())),SUB),0);
        if(history.canUndo())sub.addView(ui.btn("Undo",INK,MINT,()->change(true)));
        if(history.canRedo())sub.addView(ui.btn("Redo",INK,MINT,()->change(false)));
        ui.put(body,sub,15);
        if(current.steps.isEmpty()){
            ui.put(body,ui.txt("Piliin muna ang app na bubuksan. Pagkatapos, magdagdag ng tap, swipe o paghihintay.",16,SUB,false),16);
        }else {
            for(int i=0;i<current.steps.size();i++){
                final int at=i;Step step=current.steps.get(i);
                int color=step.kind==Kind.OPEN?BLUE:step.kind==Kind.WAIT?CORAL:MINT;
                ui.put(body,entry(step.kind.name(),color,(i+1)+"   "+step.title(),step.description(),
                        ()->editStep(step.copy(),at)),10);
            }
            ui.put(body,ui.txt("Ang +oras ay pahinga pagkatapos ng hakbang. Pindutin ang hakbang para i-edit o ilipat.",13,SUB,false),14);
        }
        if(!store.status().isEmpty())ui.put(body,ui.txt(store.status(),13,SUB,false),16);
        LinearLayout bar=ui.row();
        if(current.steps.isEmpty())ui.put(footer,ui.primary("Pumili ng app",this::newStep),0);
        else{
            ui.grow(bar,ui.alt("＋   Hakbang",this::newStep),0);
            ui.grow(bar,ui.primary("▶   Run",this::confirmRun),10);ui.put(footer,bar,0);
        }
    }
    private LinearLayout sheet(String title,String desc){
        dismiss();
        Dialog d=new Dialog(this);dialog=d;
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=ui.col(); ui.pad(box,19,20);
        ui.put(box,ui.txt(title,22,TEXT,true),0);
        if(!desc.isEmpty())ui.put(box,ui.txt(desc,14,SUB,false),10);
        ScrollView wrap=new ScrollView(this);wrap.addView(box,new ScrollView.LayoutParams(MATCH,WRAP));
        d.setContentView(wrap);d.setCanceledOnTouchOutside(true);
        d.setOnDismissListener(x->{if(dialog==d)dialog=null;});
        Window w=d.getWindow();
        w.setBackgroundDrawable(ui.shape(CARD,24,LINE));w.setDimAmount(.65f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.show();
        w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-ui.dp(28),ui.dp(500)),WRAP);
        return box;
    }
    private void cancel(LinearLayout box){ui.put(box,ui.btn("Kanselahin",CARD,SUB,this::dismiss),7);}
    private void setup(){
        LinearLayout box=sheet("GeoFlow Controls","Kailangan ang Android Accessibility para magpadala ng mga tap at swipe sa ibang app.");
        ui.put(box,ui.txt("Kapag naka-enable, puwedeng makita ng serbisyo ang impormasyon sa aktibong window at kontrolin ang screen. Sinusuri ang package at hangganan ng window. Sa hakbang na Teksto, sinusuri rin ang uri at focus ng field at pinapalitan ang laman nito. Sa Social Automation, sinusuri rin ang mga label ng video controls. Walang screenshot.",15,TEXT,false),14);
        ui.put(box,ui.txt("Lokal ang mga routine at huling 50 run. Kasama ang inilagay mong teksto sa JSON kung mag-e-export ka. Walang internet permission. Ikaw ang magsisimula ng bawat run. I-drag ang kaliwang bahagi ng controls para ilipat. Pindutin ang Stop para huminto.",14,SUB,false),13);
        ui.put(box,ui.txt("Sa Accessibility, hanapin ang GeoFlow Controls sa mga naka-install na serbisyo. Maaari mo rin itong i-off doon anumang oras.",14,SUB,false),13);
        ui.put(box,ui.primary(connected?"Buksan ang Accessibility":"Nauunawaan ko · Buksan ang settings",()->{
            dismiss();
            try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
            catch(ActivityNotFoundException e){toast("Buksan ang Settings → Accessibility.");}
        }),17);
        cancel(box);
    }
    private boolean canStart(){
        FlowService f=FlowService.instance;
        if(f==null){setup();return false;}
        if(f.occupied()){toast("May aktibong routine. Pindutin muna ang Stop.");return false;}
        return true;
    }
    private void confirmRun(){
        String issue=current.runError();
        if(issue!=null){toast(issue);return;}
        if(!canStart())return;
        StringBuilder apps=new StringBuilder();
        for(Step step:current.steps)if(step.kind==Kind.OPEN){
            if(Apps.launchIntent(this,step)==null){
                LinearLayout box=sheet("Hindi makita ang "+step.label,"I-install muna ang app, o palitan ang target ng hakbang na ito.");
                ui.put(box,ui.primary("Palitan ang app",()->chooseApp(step.copy(),current.steps.indexOf(step))),14);
                cancel(box);return;
            }
            if(apps.length()>0)apps.append(" → ");
            apps.append(step.label);
            if(!PRACTICE.equals(step.pkg))apps.append(" (").append(step.pkg).append(")");
        }
        LinearLayout box=sheet("Patakbuhin ang routine?",current.name+"\n"+current.steps.size()+" hakbang  ·  "+current.rounds+"×  ·  "+current.startSeconds+" s countdown");
        ui.put(box,ui.txt(apps.toString(),15,MINT,true),14);
        ui.put(box,ui.txt("Tinatayang tagal  ·  "+clock(current.estimate())+" + pag-load at mga pause",14,SUB,false),10);
        for(int i=0;i<current.steps.size();i++){
            Step step=current.steps.get(i);
            if(step.kind==Kind.TEXT)ui.put(box,ui.txt("Hakbang "+(i+1)+" · Papalitan ang laman ng field ng “"+step.text+"”",15,CORAL,true),12);
        }
        ui.put(box,ui.txt("Tiyaking tama ang pahina at mga coordinate. Maaaring magbago ang layout ng app. Bantayan ang run at gamitin ang Stop kung kailangan.",15,TEXT,false),15);
        ui.put(box,ui.primary("Simulan",()->{dismiss();if(canStart())FlowService.instance.run(current,false);}),20);
        ui.put(box,ui.alt("Isa-isang hakbang",()->{dismiss();if(canStart())FlowService.instance.run(current,true);}),9);
        ui.put(box,ui.txt("Sa isa-isang mode, pindutin ang Resume bago ang susunod na hakbang. Kasama sa iisang hakbang ang lahat ng ulit nito.",13,SUB,false),8);
        cancel(box);
    }
    private void options(){
        LinearLayout box=sheet("Mga opsyon",current.name);
        ui.put(box,ui.alt("Palitan ang pangalan",()->nameRoutine(current)),16);
        ui.put(box,ui.alt("Countdown at pag-ulit",this::timing),9);
        ui.put(box,ui.alt(current.pinned?"Alisin sa paborito":"★   Ilagay sa paborito",()->{
            history.remember(current);current.pinned=!current.pinned;save();
        }),9);
        ui.put(box,ui.alt("I-export ang routine",()->exportPrompt(current)),9);
        ui.put(box,ui.alt("Gumawa ng kopya",()->addRoutine(current.copy(true))),9);
        ui.put(box,ui.btn("Burahin ang routine",0xff40262d,RED,()->{
            LinearLayout ask=sheet("Burahin ang routine?",current.name+" at lahat ng hakbang nito ay mabubura.");
            ui.put(ask,ui.btn("Burahin",RED,INK,()->{routines.remove(current);current=null;save();}),16);
            cancel(ask);
        }),9);
        cancel(box);
    }
    private void nameRoutine(Routine target){
        LinearLayout box=sheet(target==null?"Bagong routine":"Palitan ang pangalan","");
        EditText name=ui.field("Pangalan ng routine",target==null?"":target.name,false,false);
        ui.put(box,name,17);
        ui.put(box,ui.primary(target==null?"Gumawa ng routine":"I-save",()->{
            String value=name.getText().toString().trim();
            if(value.isEmpty() || !clean(value)){name.setError("Maglagay ng pangalan sa isang linya");return;}
            if(target==null)addRoutine(new Routine(value));
            else{history.remember(target);target.name=value;save();}
        }),15);
        cancel(box);
    }
    private int value(EditText field){
        try{return Integer.parseInt(field.getText().toString());}catch(NumberFormatException e){return -1;}
    }
    private int coord(EditText field){
        try{
            java.math.BigDecimal n=new java.math.BigDecimal(field.getText().toString().replace(',','.'));
            return n.movePointRight(2).intValueExact();
        }catch(ArithmeticException | NumberFormatException e){return -1;}
    }
    private EditText numeric(LinearLayout box,String label,int n,boolean pct){
        ui.put(box,ui.txt(label,13,SUB,true),13);
        EditText e=ui.field(label,pct?number(n):String.valueOf(n),true,pct);
        ui.put(box,e,7);return e;
    }
    private void timing(){
        LinearLayout box=sheet("Timing","Sa bawat ulit, magsisimula sa unang hakbang.");
        EditText times=numeric(box,"Bilang ng ulit  ·  1–20",current.rounds,false);
        EditText sec=numeric(box,"Countdown  ·  1–30 segundo",current.startSeconds,false);
        EditText gap=numeric(box,"Pahinga sa pagitan ng round  ·  0–60000 ms",current.roundGap,false);
        ui.put(box,ui.primary("I-save",()->{
            if(value(gap)<0 || value(gap)>60000){gap.setError("0–60000");return;}
            if(value(times)<1 || value(times)>MAX_ROUNDS){times.setError("1–20");return;}
            if(value(sec)<1 || value(sec)>30){sec.setError("1–30");return;}
            history.remember(current);current.roundGap=value(gap);
            current.rounds=value(times);current.startSeconds=value(sec);save();
        }),16);
        cancel(box);
    }
    private void newStep(){newStep(current.steps.size());}
    private void newStep(int index){
        if(current.steps.size()>=MAX_STEPS){toast("Hanggang "+MAX_STEPS+" hakbang ang isang routine.");return;}
        if(index==0){chooseApp(null,index,true);return;}
        LinearLayout box=sheet("Dagdag na hakbang","Aktibong app · "+current.targetBefore(index).label);
        ui.put(box,entry("OPEN",BLUE,"Buksan ang app","Lumipat sa ibang app",()->chooseApp(null,index,true)),14);
        ui.put(box,entry("TAP",MINT,"Tap / Long press","Pumili ng punto at tagal",()->editStep(new Step(Kind.TAP),index,true)),8);
        ui.put(box,entry("TAP",BLUE,"Double tap","Dalawang mabilis na tap",()->editStep(Step.doubleTap(),index,true)),8);
        ui.put(box,entry("SWIPE",MINT,"Swipe","Kahit anong direksiyon",()->editStep(new Step(Kind.SWIPE),index,true)),8);
        ui.put(box,entry("WAIT",CORAL,"Maghintay","Maglaan ng oras sa pag-load",()->editStep(new Step(Kind.WAIT),index,true)),8);
        ui.put(box,entry("BACK",BLUE,"Back","Bumalik sa loob ng app",()->editStep(new Step(Kind.BACK),index,true)),8);
        ui.put(box,entry("PAUSE",CORAL,"Hintayin ang Resume","Manu-manong ihanda ang screen",()->editStep(new Step(Kind.PAUSE),index,true)),8);
        ui.put(box,entry("TEXT",BLUE,"Ilagay ang teksto","Para sa napiling text field",()->editStep(new Step(Kind.TEXT),index,true)),8);
        cancel(box);
    }
    private void chooseApp(Step replacing,int index){chooseApp(replacing,index,false);}
    private void chooseApp(Step replacing,int index,boolean insert){
        LinearLayout box=sheet("Pumili ng app","Mga app na may launcher sa profile na ito.");
        Dialog host=dialog;
        EditText query=ui.field("Hanapin ang app o package","",false,false);ui.put(box,query,12);
        TextView result=ui.txt("Kinukuha ang mga app…",13,SUB,false);ui.put(box,result,10);
        ListView apps=new ListView(this){
            @Override public boolean dispatchTouchEvent(MotionEvent event){
                getParent().requestDisallowInterceptTouchEvent(event.getActionMasked()!=MotionEvent.ACTION_UP &&
                        event.getActionMasked()!=MotionEvent.ACTION_CANCEL);
                return super.dispatchTouchEvent(event);
            }
        };
        apps.setDivider(new ColorDrawable(LINE));apps.setDividerHeight(1);
        apps.setNestedScrollingEnabled(true);
        int height=Math.max(ui.dp(144),Math.min(ui.dp(388),getResources().getDisplayMetrics().heightPixels/2));
        box.addView(apps,new LinearLayout.LayoutParams(MATCH,height));
        cancel(box);
        worker.execute(()->{
            final ArrayList<Step> all;
            try{all=Apps.choices(this);}
            catch(RuntimeException e){
                runOnUiThread(()->{if(dialog==host)result.setText("Hindi makuha ang mga app. Subukan muli.");});
                return;
            }
            runOnUiThread(()->{
                if(isDestroyed() || dialog!=host || !host.isShowing())return;
                ArrayList<Step> filtered=new ArrayList<>(all);
                BaseAdapter adapter=new BaseAdapter(){
                    @Override public int getCount(){return filtered.size();}
                    @Override public Step getItem(int i){return filtered.get(i);}
                    @Override public long getItemId(int i){return i;}
                    @Override public View getView(int pos,View reuse,ViewGroup parent){
                        Step s=getItem(pos);
                        LinearLayout row=ui.row();ui.pad(row,3,12);
                        ImageView icon=new ImageView(MainActivity.this);
                        try{
                            if(PRACTICE.equals(s.pkg))icon.setImageResource(R.mipmap.ic_launcher);
                            else icon.setImageDrawable(getPackageManager().getActivityIcon(new ComponentName(s.pkg,s.activity)));
                        }catch(PackageManager.NameNotFoundException | RuntimeException ignored){icon.setImageResource(R.drawable.mark);}
                        row.addView(icon,ui.dp(36),ui.dp(36));
                        LinearLayout names=ui.col();ui.put(names,ui.txt(s.label,16,TEXT,true),0);
                        ui.put(names,ui.txt(PRACTICE.equals(s.pkg)?"GeoFlow":s.pkg,12,SUB,false),3);
                        ui.grow(row,names,12);return row;
                    }
                };
                apps.setAdapter(adapter);
                apps.setOnItemClickListener((p,v,pos,id)->{
                    Step next=filtered.get(pos).copy();
                    if(replacing!=null)next.delay=replacing.delay;
                    editStep(next,index,insert);
                });
                TextWatcher filter=new TextWatcher(){
                    @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                    @Override public void onTextChanged(CharSequence s,int start,int before,int count){}
                    @Override public void afterTextChanged(Editable e){
                        filtered.clear();String q=e.toString().toLowerCase(Locale.ROOT).trim();
                        for(Step s:all)if((s.label+" "+s.pkg).toLowerCase(Locale.ROOT).contains(q))filtered.add(s);
                        result.setText(filtered.isEmpty()?"Walang nahanap.":filtered.size()+" resulta");
                        adapter.notifyDataSetChanged();apps.setSelection(0);
                    }
                };
                query.addTextChangedListener(filter);filter.afterTextChanged(query.getText());
            });
        });
    }
    private EditText[] pointFields(LinearLayout box,String label,int x,int y){
        LinearLayout row=ui.row(),left=ui.col(),right=ui.col();
        ui.grow(row,left,0);ui.grow(row,right,10);ui.put(box,row,0);
        return new EditText[]{numeric(left,label+" X (%)",x,true),numeric(right,label+" Y (%)",y,true)};
    }
    private void editStep(Step s,int index){editStep(s,index,false);}
    private void editStep(Step s,int index,boolean insert){
        boolean existing=!insert && index<current.steps.size();
        boolean gesture=s.kind==Kind.SWIPE || s.kind==Kind.TAP;
        String info=gesture?"Mula sa kaliwang itaas ang X at Y. Gumamit ng 0–100% ng buong screen, hanggang 2 decimal.":
                s.kind==Kind.OPEN?(PRACTICE.equals(s.pkg)?"Lokal na demo":s.pkg):
                s.kind==Kind.TEXT?"I-tap muna ang text field. Papalitan ng hakbang na ito ang buong laman. Huwag maglagay ng password, OTP o sensitibong detalye. Kasama ang teksto sa backup.":
                s.kind==Kind.PAUSE?"Mananatiling nakahinto ang routine hanggang pindutin mo ang Resume sa controls.":
                s.kind==Kind.BACK?"Hihinto ang routine kapag lumabas sa piniling app.":"1 segundo = 1000 ms";
        LinearLayout box=sheet(s.kind==Kind.TAP?"Tap / Long press":s.title(),info);
        if(s.kind==Kind.OPEN)ui.put(box,ui.alt("Palitan ang app",()->chooseApp(s,index,insert)),12);
        TextView locate=gesture?ui.btn("◎   Pumili sa screen",TILE,MINT,()->{}):null;
        if(gesture)ui.put(box,locate,14);
        EditText[] start=gesture?pointFields(box,s.kind==Kind.TAP?"Tap":"Simula",s.x,s.y):null;
        EditText[] end=s.kind==Kind.SWIPE?pointFields(box,"Dulo",s.endX,s.endY):null;
        if(end!=null){
            LinearLayout presets=ui.row();
            int[][] points={{50,76,50,25},{50,25,50,76},{80,50,20,50},{20,50,80,50}};
            String[] arrows={"↑","↓","←","→"};
            String[] labels={"Pataas","Pababa","Pakaliwa","Pakanan"};
            for(int i=0;i<4;i++){
                final int[] xy=points[i];
                TextView btn=ui.alt(arrows[i],()->{
                    start[0].setText(""+xy[0]);start[1].setText(""+xy[1]);
                    end[0].setText(""+xy[2]);end[1].setText(""+xy[3]);
                });
                btn.setContentDescription(labels[i]);btn.setTextSize(19);ui.pad(btn,4,5);
                ui.grow(presets,btn,i==0?0:6);
            }
            ui.put(box,presets,9);
        }
        EditText content=s.kind==Kind.TEXT?ui.field("Tekstong ilalagay","",false,false):null;
        if(content!=null){
            content.setInputType(InputType.TYPE_CLASS_TEXT);
            content.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            content.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_TEXT)});
            content.setText(s.text);ui.put(box,content,15);
        }
        EditText duration=(gesture || s.kind==Kind.WAIT)?numeric(box,s.kind==Kind.WAIT?
                "Tagal  ·  100–60000 ms":"Tagal  ·  40–3000 ms",s.duration,false):null;
        EditText times=gesture?numeric(box,"Ulit ng gesture  ·  1–30",s.repeats,false):null;
        EditText interval=gesture?numeric(box,"Pagitan ng ulit  ·  60–60000 ms",s.interval,false):null;
        EditText delay=s.kind==Kind.WAIT || s.kind==Kind.PAUSE?null:numeric(box,"Pahinga pagkatapos  ·  0–60000 ms",s.delay,false);
        Runnable read=()->{
            if(start!=null){s.x=coord(start[0]);s.y=coord(start[1]);}
            if(end!=null){s.endX=coord(end[0]);s.endY=coord(end[1]);}
            if(duration!=null)s.duration=value(duration);
            if(times!=null){s.repeats=value(times);s.interval=value(interval);}
            if(content!=null)s.text=content.getText().toString();
            if(delay!=null)s.delay=value(delay);
        };
        if(locate!=null)locate.setOnClickListener(v->{
            read.run();
            Step timing=s.copy();timing.x=timing.y=5000;timing.endX=timing.endY=2500;
            if(timing.error()!=null){toast(timing.error());return;}
            if(!canStart())return;
            Step target=current.targetBefore(index);
            LinearLayout q=sheet("Pumili sa "+target.label,"Bubuksan ang app. Iposisyon ang pahina, saka pindutin ang Piliin sa lumulutang na controls. "+
                    (s.kind==Kind.TAP?"I-tap ang lokasyon.":"I-drag mula simula hanggang dulo.")+
                    " Sa overlay lang makukuha ang gesture. Bumalik sa editor at i-save ang hakbang.");
            ui.put(q,ui.primary("Buksan at pumili",()->{
                dismiss(); if(canStart())FlowService.instance.locate(current,s,index,insert);
            }),16);
            ui.put(q,ui.alt("Bumalik",()->editStep(s,index,insert)),8);
        });
        ui.put(box,ui.primary(existing?"I-save ang hakbang":"Idagdag",()->{
            read.run();
            if(s.error()!=null){toast(s.error());return;}
            history.remember(current);
            if(existing)current.steps.set(index,s);else current.steps.add(index,s);
            save();
            if(!existing && index==current.steps.size()-1)scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        }),18);
        if(existing){
            LinearLayout actions=ui.row();
            if(index>0 && (index>1 || s.kind==Kind.OPEN))
                ui.grow(actions,ui.alt("↑  Itaas",()->move(index,-1)),0);
            if(index+1<current.steps.size() && (index>0 || current.steps.get(1).kind==Kind.OPEN))
                ui.grow(actions,ui.alt("↓  Ibaba",()->move(index,1)),actions.getChildCount()==0?0:8);
            if(actions.getChildCount()!=0)ui.put(box,actions,8);
            if(current.steps.size()<MAX_STEPS)ui.put(box,ui.alt("Magsingit pagkatapos nito",()->newStep(index+1)),8);
            if(current.steps.size()<MAX_STEPS)ui.put(box,ui.alt("Kopyahin ang hakbang",()->{
                read.run();if(s.error()!=null){toast(s.error());return;}
                history.remember(current);current.steps.add(index+1,s.copy());save();
            }),8);
            if(index>0 || current.steps.size()==1 || current.steps.get(1).kind==Kind.OPEN){
                ui.put(box,ui.btn("Alisin",CARD,RED,()->{
                    LinearLayout ask=sheet("Alisin ang hakbang?",current.steps.get(index).title());
                    ui.put(ask,ui.btn("Alisin",RED,INK,()->{history.remember(current);current.steps.remove(index);save();}),16);
                    cancel(ask);
                }),7);
            }
        }
        cancel(box);
    }
    private void move(int index,int delta){
        history.remember(current);Collections.swap(current.steps,index,index+delta);save();
    }
    private void plan(){
        if(!canStart())return;
        Step target=current.targetBefore(current.steps.size());
        if(target==null || Apps.launchIntent(this,target)==null){toast("Palitan muna ang app na bubuksan.");return;}
        LinearLayout box=sheet("Sunod-sunod na gesture","Sa "+target.label+" ka maglalagay ng mga bagong hakbang. Hanggang "+
                (MAX_STEPS-current.steps.size())+" pa ang puwede sa routine na ito.");
        ui.put(box,ui.txt("1. Ihanda ang screen at pindutin ang Piliin.\n\n2. Mag-tap, mag-long press o mag-swipe sa grid. May numero ang bawat galaw. Walang ipapadalang gesture sa app habang may grid.\n\n3. Pindutin ang Iposisyon kung kailangang mag-navigate. Hindi maisasama ang mga galaw sa labas ng grid.\n\n4. Pindutin ang Tapos para suriin ang mga hakbang. Hanggang 5 minuto ang pagpili.",15,TEXT,false),14);
        ui.put(box,ui.primary("Buksan at pumili",()->{
            dismiss();if(canStart())FlowService.instance.plan(current);
        }),16);
        cancel(box);
    }
    private void review(Store.Pick p){
        LinearLayout box=sheet("Suriin ang "+p.steps.size()+" galaw","Idadagdag ang mga ito sa dulo ng "+current.name+". Maaari mong i-edit ang bawat isa pagkatapos.");
        for(int i=0;i<p.steps.size();i++){
            Step s=p.steps.get(i);
            ui.put(box,ui.txt((i+1)+"    "+s.title(),16,MINT,true),14);
            ui.put(box,ui.txt(s.description(),14,SUB,false),5);
        }
        ui.put(box,ui.primary("Idagdag lahat",()->{
            if(!p.valid(current)){dismiss();toast("Nagbago ang routine. Pumili muli.");return;}
            history.remember(current);current.steps.addAll(p.steps);save();
            scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        }),18);
        cancel(box);
    }
    private void preview(){
        LinearLayout box=sheet("Preview","Pumili ng hakbang sa slider. Walang bubuksang app o ipapadalang gesture.");
        TextView heading=ui.txt("",16,MINT,true),note=ui.txt("",14,SUB,false);
        ui.put(box,heading,16);
        StepPreview diagram=new StepPreview(ui);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH,ui.dp(220));lp.topMargin=ui.dp(12);
        box.addView(diagram,lp);ui.put(box,note,10);
        SeekBar seek=new SeekBar(this);seek.setMax(current.steps.size()-1);
        seek.setContentDescription("Pumili ng hakbang");ui.put(box,seek,12);
        SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){}
            @Override public void onProgressChanged(SeekBar bar,int at,boolean user){
                Step s=current.steps.get(at);diagram.bind(s);
                heading.setText((at+1)+" / "+current.steps.size()+"    "+s.title());
                Step target=current.targetBefore(at+1);
                note.setText(target.label+"   ·   "+s.description()+(s.kind==Kind.TEXT?"\n“"+s.text+"”":""));
            }
        };
        seek.setOnSeekBarChangeListener(listener);listener.onProgressChanged(seek,0,false);
        LinearLayout arrows=ui.row();
        ui.grow(arrows,ui.alt("Nakaraan",()->seek.setProgress(Math.max(0,seek.getProgress()-1))),0);
        ui.grow(arrows,ui.alt("Susunod",()->seek.setProgress(Math.min(seek.getMax(),seek.getProgress()+1))),8);
        ui.put(box,arrows,10);
        ui.put(box,ui.primary("I-edit ang hakbang",()->{
            int at=seek.getProgress();editStep(current.steps.get(at).copy(),at);
        }),10);
        ui.put(box,ui.btn("Isara",CARD,SUB,this::dismiss),6);
    }
    private void showHistory(){
        JSONArray data=store.history();
        LinearLayout box=sheet("Kasaysayan",data.length()==0?"Wala pang run.":"Huling "+data.length()+" run sa device. Pindutin ang tala para buksan ang routine.");
        java.text.DateFormat format=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT);
        for(int i=0;i<data.length();i++){
            JSONObject row=data.optJSONObject(i);if(row==null)continue;
            String id=row.optString("id");
            boolean ok=row.optBoolean("success",false);
            String detail=format.format(new Date(row.optLong("at")))+"   ·   "+clock(row.optLong("ms"))
                    +"\n"+row.optString("progress")+"    "+row.optString("message");
            ui.put(box,entry(ok?"PLAY":"PAUSE",ok?MINT:CORAL,row.optString("name"),detail,()->{
                if("social".equals(id)){dismiss();startActivity(new Intent(this,SocialActivity.class));return;}
                Routine r=find(id);if(r!=null)select(r);else toast("Nabura na ang routine.");
            }),10);
        }
        if(data.length()>0 || !store.status().isEmpty())ui.put(box,ui.btn("Burahin ang mga tala",CARD,RED,()->{
            LinearLayout ask=sheet("Burahin ang kasaysayan?","Mananatili ang lahat ng routine.");
            ui.put(ask,ui.btn("Burahin",RED,INK,()->{store.clearHistory();dismiss();render(true);}),17);cancel(ask);
        }),14);
        ui.put(box,ui.btn("Isara",CARD,SUB,this::dismiss),6);
    }
    private void backup(){
        LinearLayout box=sheet("Backup at paglipat","JSON ang gamit. Puwedeng mag-import ng mga kopya nang walang pinapalitang routine. Hindi kasama ang kasaysayan.");
        if(!routines.isEmpty())ui.put(box,ui.primary("I-export lahat ("+routines.size()+")",()->exportPrompt(null)),16);
        ui.put(box,ui.alt("Mag-import mula sa JSON",()->{
            dismiss();
            openDocument(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*"),IMPORT);
        }),10);
        ui.put(box,ui.txt("Para sa iisang routine, gamitin ang ••• sa editor. Hanggang 200 routine at 2 MiB sa bawat file.",13,SUB,false),12);
        cancel(box);
    }
    private void exportPrompt(Routine r){
        LinearLayout box=sheet("I-export ang "+(r==null?"lahat":r.name)+"?",
                "Makikita sa JSON ang mga target app, coordinate at anumang tekstong inilagay mo sa mga hakbang. Pumili ng pribadong lokasyon.");
        ui.put(box,ui.primary("Pumili ng lokasyon",()->{
            exportId=r==null?"*":r.id;
            dismiss();
            openDocument(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE,r==null?"GeoFlow-backup.json":"GeoFlow-routine.json"),EXPORT);
        }),16);
        cancel(box);
    }
    private void openDocument(Intent intent,int code){
        try{startActivityForResult(intent,code);}
        catch(ActivityNotFoundException | SecurityException ex){toast("Walang magagamit na file picker sa device.");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if((code!=IMPORT && code!=EXPORT) || result!=RESULT_OK || data==null)return;
        Uri uri=data.getData();
        if(uri==null || !"content".equals(uri.getScheme())){toast("Pumili ng dokumento gamit ang file picker.");return;}
        ArrayList<Routine> chosen=new ArrayList<>();
        if(code==EXPORT){
            if("*".equals(exportId)){for(Routine r:routines)chosen.add(r.copy(false));}
            else if(find(exportId)!=null)chosen.add(find(exportId).copy(false));
            exportId=null;
            if(chosen.isEmpty()){toast("Hindi makita ang napiling routine.");return;}
        }
        worker.execute(()->{
            try{
                if(code==EXPORT){
                    byte[] bytes=Codec.pack(chosen).getBytes(StandardCharsets.UTF_8);
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new java.io.IOException();
                        out.write(bytes);out.flush();
                    }
                    runOnUiThread(()->toast("Na-export ang "+chosen.size()+" routine."));
                }else{
                    ArrayList<Routine> imported;
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        imported=Codec.unpack(Codec.read(in));
                    }
                    runOnUiThread(()->{
                        if(!isDestroyed() && !isFinishing())confirmImport(imported);
                    });
                }
            }catch(Exception e){
                runOnUiThread(()->toast(code==IMPORT?
                        "Hindi tinanggap ang file. Pumili ng wastong GeoFlow JSON hanggang 2 MiB.":
                        "Hindi nai-save ang backup. Suriin ang lokasyon o mag-export nang paisa-isa."));
            }
        });
    }
    private void confirmImport(ArrayList<Routine> incoming){
        LinearLayout box=sheet("Magdagdag ng "+incoming.size()+" routine?",
                "Bagong mga kopya ang ise-save. Suriin muna ang bawat hakbang bago mag-run. Hindi kusang tatakbo ang mga ito.");
        HashSet<String> names=new HashSet<>();
        for(Routine r:routines)names.add(r.name);
        for(Routine r:incoming){
            String base=r.name;
            int n=2;
            while(!names.add(r.name))r.name=shortName(base," ("+(n++)+")");
            StringBuilder detail=new StringBuilder();
            int fields=0;
            for(Step s:r.steps){
                if(s.kind==Kind.OPEN){
                    if(detail.length()>0)detail.append(" → ");
                    detail.append(PRACTICE.equals(s.pkg)?"Practice":s.pkg);
                }
                if(s.kind==Kind.TEXT)fields++;
            }
            ui.put(box,ui.txt(r.name+"   ·   "+r.steps.size()+" hakbang",16,TEXT,true),13);
            if(detail.length()>0)ui.put(box,ui.txt(detail.toString(),13,SUB,false),5);
            if(fields>0)ui.put(box,ui.txt(fields+" hakbang na papalit sa laman ng field",13,CORAL,true),5);
        }
        ui.put(box,ui.primary("Idagdag bilang kopya",()->{
            routines.addAll(0,incoming);search="";current=null;history.clear();save();scroll.scrollTo(0,0);
            toast("Nadagdag ang "+incoming.size()+" routine.");
        }),17);
        cancel(box);
    }
}
