package com.geo.geoflow;

import android.accessibilityservice.*;
import android.app.KeyguardManager;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.text.InputType;
import android.view.accessibility.*;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static com.geo.geoflow.Routine.*;

/** One visible session at a time. No exported start command or background replay. */
public final class FlowService extends AccessibilityService {
    static FlowService instance;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Controls controls;
    private SocialSession social;
    private Routine routine;
    private RunCursor cursor;
    private Step pick,target;
    private final ArrayList<Step> marks=new ArrayList<>();
    private int pickAt,remainingSeconds,generation;
    private boolean paused,armed,ready,registered,batch,inserting,stepMode;
    private long openDeadline,sessionDeadline,started,due,pauseAt;
    private Runnable pending;
    private String caption,progress;
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){
                if(social!=null)social.end("Naka-off ang screen.");
                finish("Naka-off ang screen.",false);
            }
        }
    };
    @Override protected void onServiceConnected(){
        super.onServiceConnected();instance=this;
        if(!registered){
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(screen,filter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(screen,filter);
            registered=true;
        }
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent ignored){}
    @Override public void onInterrupt(){if(social!=null)social.end("Naantala ng Android.");finish("Naantala ng Android.",false);}
    @Override public boolean onUnbind(Intent intent){release();return super.onUnbind(intent);}
    @Override public void onDestroy(){release();super.onDestroy();}
    private void release(){
        if(social!=null)social.end("Nadiskonekta ang serbisyo.");
        finish("Nadiskonekta ang serbisyo.",false);
        if(registered){unregisterReceiver(screen);registered=false;}
        if(instance==this)instance=null;
    }
    boolean busy(){return routine!=null;}
    boolean occupied(){return busy() || social!=null;}
    boolean isUnlocked(){return unlocked();}
    void startSocial(SocialPlan plan){
        if(occupied()){toast("May aktibong session. Pindutin muna ang Stop.");return;}
        social=new SocialSession(this,plan);
        social.start();
    }
    void socialEnded(SocialSession owner){if(social==owner)social=null;}
    boolean practiceField(){
        if(!busy() || target==null || !PRACTICE.equals(target.pkg))return false;
        int start=pick==null?cursor.index:pickAt;
        for(int i=start;i<routine.steps.size();i++){
            Step s=routine.steps.get(i);
            if(i>start && s.kind==Kind.OPEN)break;
            if(s.kind==Kind.TEXT)return true;
        }
        return false;
    }
    private boolean unlocked(){
        return getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    private long now(){return SystemClock.elapsedRealtime();}
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}

    void run(Routine source,boolean manual){begin(source,null,0,false,false,manual);}
    void locate(Routine source,Step draft,int at,boolean insert){begin(source,draft,at,false,insert,false);}
    void plan(Routine source){begin(source,new Step(Kind.TAP),source.steps.size(),true,true,false);}

    private void begin(Routine source,Step draft,int at,boolean multi,boolean insert,boolean manual){
        if(occupied()){toast("May aktibong routine. Pindutin muna ang Stop.");return;}
        if(!unlocked()){toast("I-unlock muna ang screen.");return;}
        String issue=draft==null?source.runError():source.error();
        if(issue!=null){toast(issue);return;}
        if(draft!=null && (source.targetBefore(at)==null || at>source.steps.size()
                || (multi || insert) && source.steps.size()>=MAX_STEPS)){toast("Suriin ang bilang ng hakbang.");return;}
        generation++;
        routine=source.copy(false);cursor=new RunCursor(routine);
        pick=draft==null?null:draft.copy();batch=multi;inserting=insert;stepMode=manual;
        marks.clear();pickAt=at;remainingSeconds=routine.startSeconds;progress="Countdown";
        target=null;paused=armed=ready=false;pending=null;
        started=now();sessionDeadline=started+(pick==null?MAX_TIME:multi?300000L:120000L);
        try{
            controls=new Controls(this);
            controls.show(pick!=null,batch);
            main.postDelayed(pulse,180);
            if(pick==null)countdown();else open(routine.targetBefore(at));
        }catch(RuntimeException e){finish("Hindi maipakita ang controls. Suriin ang Accessibility.",true);}
    }
    private boolean guard(){
        if(!busy())return false;
        if(!unlocked() || !controls.sameDisplay()){
            finish("Nag-lock o nagbago ang screen. Itinigil ang routine.",true);return false;
        }
        if(now()>=sessionDeadline){finish("Naabot ang limitasyon sa oras.",true);return false;}
        if(!controls.ready() && now()-started>800){finish("Hindi makita ang Stop control.",true);return false;}
        if(ready && !matches(null)){
            finish("Wala na sa harap ang napiling app.",true);return false;
        }
        return true;
    }
    private final Runnable pulse=new Runnable(){
        @Override public void run(){
            try{if(guard())main.postDelayed(this,180);}
            catch(RuntimeException e){finish("Hindi masuri ang screen.",true);}
        }
    };
    // Separate the safety heartbeat from exact delays such as the gap between two taps.
    private final Runnable wake=()->{
        if(paused || pending==null)return;
        try{
            if(!guard())return;
            Runnable next=pending;pending=null;next.run();
        }catch(RuntimeException ex){finish("Hindi naisagawa ang hakbang.",true);}
    };
    private void after(int ms,Runnable next){
        main.removeCallbacks(wake);pending=next;due=(paused?pauseAt:now())+ms;
        if(!paused)main.postDelayed(wake,ms);
    }
    private void say(String msg){caption=msg;if(!paused)controls.label(msg);}
    private void countdown(){
        if(remainingSeconds==0){execute();return;}
        say("Simula · "+remainingSeconds--+" s");after(1000,this::countdown);
    }
    private void execute(){
        if(cursor.done){finish("Tapos · "+routine.name+" ("+routine.rounds+"×)",true,true);return;}
        Step s=cursor.step();
        progress=cursor.progress();
        say(progress+"\n"+s.title());
        if(s.kind==Kind.OPEN){open(s);return;}
        if(!ready || !matches(null)){finish("Hindi aktibo ang napiling app.",true);return;}
        switch(s.kind){
            case WAIT:after(s.duration,this::complete);break;
            case PAUSE:hold(this::complete,"Hintay");break;
            case TEXT:fill(s);break;
            case BACK:
                if(performGlobalAction(GLOBAL_ACTION_BACK))complete();
                else finish("Hindi pinayagan ang Back.",true);
                break;
            case TAP:case SWIPE:gesture(s,false);break;
            default:finish("Hindi kilalang hakbang.",true);
        }
    }
    private void complete(){
        boolean wasPause=cursor.step().kind==Kind.PAUSE;
        int delay=cursor.advance();
        after(delay,()->{
            if(stepMode && !cursor.done && cursor.repeat==0 && !wasPause && cursor.step().kind!=Kind.PAUSE){
                hold(this::execute,"Susunod\n"+cursor.progress());
            }else execute();
        });
    }
    private void hold(Runnable next,String label){
        paused=true;pauseAt=now();after(0,next);controls.label(label);controls.action("Resume");
    }
    private void open(Step step){
        ready=false;target=step;
        Intent intent=Apps.launchIntent(this,target);
        if(intent==null){finish("Hindi makita ang "+target.label+". Pumili ng ibang app.",true);return;}
        say("Binubuksan…");
        try{startActivity(intent);}
        catch(RuntimeException e){finish("Hindi mabuksan ang "+target.label+".",true);return;}
        openDeadline=now()+45000;
        after(300,this::waitForTarget);
    }
    private void waitForTarget(){
        if(matches(null)){
            ready=true;
            if(pick!=null){say("Iposisyon\nang app");return;}
            say(progress+"\n"+target.label);complete();
        }else if(now()>=openDeadline)finish("Hindi nakumpirma ang "+target.label+" sa loob ng 45 s.",true);
        else after(160,this::waitForTarget);
    }
    private boolean expected(AccessibilityNodeInfo node){
        return node!=null && node.getPackageName()!=null &&
                Apps.expected(this,target).contentEquals(node.getPackageName());
    }
    private boolean matches(Rect bounds){
        if(target==null || PRACTICE.equals(target.pkg) && !PracticeActivity.visible)return false;
        AccessibilityNodeInfo root=null;
        try{
            root=getRootInActiveWindow();
            if(!expected(root))return false;
            if(bounds!=null)root.getBoundsInScreen(bounds);
            return true;
        }catch(RuntimeException e){return false;}
        finally{if(root!=null)root.recycle();}
    }
    // Only the focused, visible, editable text field in the same active window is eligible.
    // Do not request field text, traverse the tree, use the clipboard, or simulate Enter.
    private void fill(Step s){
        AccessibilityNodeInfo root=null,field=null;
        try{
            root=getRootInActiveWindow();
            if(expected(root))field=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if(!expected(field) || field.getWindowId()!=root.getWindowId() || !field.isEditable()
                    || !field.isFocused() || !field.isEnabled() || !field.isVisibleToUser()
                    || !field.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT)){
                finish("Pumili muna ng suportadong text field sa target app.",true);return;
            }
            int type=field.getInputType(),v=type & InputType.TYPE_MASK_VARIATION;
            if(field.isPassword() || (type & InputType.TYPE_MASK_CLASS)!=InputType.TYPE_CLASS_TEXT
                    || v==InputType.TYPE_TEXT_VARIATION_PASSWORD || v==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || v==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD){
                finish("Hindi puwede ang password o ganitong uri ng field.",true);return;
            }
            Bundle args=new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,s.text);
            if(matches(null) && field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args))complete();
            else finish("Hindi pinayagan ng app ang paglagay ng teksto.",true);
        }finally{
            if(field!=null && field!=root)field.recycle();
            if(root!=null)root.recycle();
        }
    }
    private boolean clearPath(int x,int y,int x2,int y2){
        Rect bounds=new Rect();
        if(!matches(bounds) || !bounds.contains(x,y) || !bounds.contains(x2,y2))return false;
        List<AccessibilityWindowInfo> windows=getWindows();
        try{
            for(AccessibilityWindowInfo w:windows){
                if(w.getType()==AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY)continue;
                if(w.isActive() && w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION)return true;
                w.getBoundsInScreen(bounds);
                if(Controls.crosses(bounds,x,y,x2,y2))return false;
            }
        }finally{for(AccessibilityWindowInfo w:windows)w.recycle();}
        return false;
    }
    private void gesture(Step s,boolean moved){
        if(!controls.ready()){finish("Hindi makita ang Stop control.",true);return;}
        Point size=controls.display();
        int x=pixels(s.x,size.x),y=pixels(s.y,size.y);
        int x2=s.kind==Kind.TAP?x:pixels(s.endX,size.x);
        int y2=s.kind==Kind.TAP?y:pixels(s.endY,size.y);
        if(!clearPath(x,y,x2,y2)){
            finish("May nakaharang o labas sa app ang gesture. Suriin ang mga coordinate.",true);return;
        }
        if(controls.moveAway(x,y,x2,y2)){
            if(moved)finish("Nakaharang ang controls. Ilipat ang gesture.",true);
            else after(270,()->gesture(s,true));
            return;
        }
        Path path=new Path();path.moveTo(x,y);
        if(s.kind==Kind.SWIPE)path.lineTo(x2,y2);
        GestureDescription gesture=new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path,0,s.duration)).build();
        final int token=generation;
        boolean accepted=dispatchGesture(gesture,new GestureResultCallback(){
            @Override public void onCompleted(GestureDescription g){
                if(token==generation && busy())complete();
            }
            @Override public void onCancelled(GestureDescription g){
                if(token==generation && busy())finish("Nakansela ang gesture. Huminto ang routine.",true);
            }
        },main);
        if(!accepted){finish("Tinanggihan ng Android ang gesture.",true);return;}
        after(s.duration+4500,()->finish("Walang tugon mula sa Android.",true));
    }
    void toggle(){
        if(social!=null){social.toggle();return;}
        if(!busy())return;
        if(pick!=null){
            if(!ready || !matches(null))return;
            armed=!armed;
            try{
                if(armed)controls.arm(pick.kind==Kind.SWIPE,batch?marks:null);
                else{controls.disarm();controls.action("Piliin");say("Iposisyon\nang app");}
            }catch(RuntimeException e){finish("Hindi mabuksan ang coordinate picker.",true);}
            return;
        }
        if(!paused){
            paused=true;pauseAt=now();main.removeCallbacks(wake);
            controls.label("Naka-pause");controls.action("Resume");
        }else{
            paused=false;long offset=now()-pauseAt;
            due+=offset;openDeadline+=offset;
            controls.label(caption);controls.action("Pause");
            if(pending!=null)main.postDelayed(wake,Math.max(0L,due-now()));
        }
    }
    void captured(int x,int y,int endX,int endY,int ms,boolean drag){
        if(!busy() || pick==null || !armed || !guard())return;
        if(batch){
            if(marks.size()+routine.steps.size()>=MAX_STEPS){toast("Puno na. Piliin ang Tapos.");return;}
            Step mark=Step.recorded(x,y,endX,endY,ms,drag);
            if(mark.error()!=null){toast(mark.error());return;}
            marks.add(mark);controls.updateMarks(marks.size());return;
        }
        pick.x=x;pick.y=y;pick.endX=endX;pick.endY=endY;
        returnDraft();
    }
    void undoMark(){
        if(!busy() || !batch || marks.isEmpty())return;
        marks.remove(marks.size()-1);controls.updateMarks(marks.size());
    }
    void finishMarks(){
        if(!busy() || !batch || !guard())return;
        if(marks.isEmpty()){toast("Pindutin ang Piliin at maglagay ng gesture.");return;}
        returnDraft();
    }
    private void returnDraft(){
        new Store(this).picked(routine,pickAt,inserting,batch,batch?marks:Collections.singletonList(pick));
        finish(null,false);
        try{startActivity(new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));}
        catch(RuntimeException ex){toast("Bumalik sa GeoFlow para i-save ang lokasyon.");}
    }
    void stopByUser(){if(social!=null){social.end("Itinigil mo ang video session.");return;}finish("Itinigil mo ang "+(pick==null?"routine.":"pagpili."),true);}
    private void finish(String message,boolean announce){finish(message,announce,false);}
    private void finish(String message,boolean announce,boolean success){
        if(!busy())return;
        generation++;main.removeCallbacksAndMessages(null);pending=null;
        if(controls!=null)controls.close();
        if(message!=null){
            Store store=new Store(this);
            if(pick==null)store.record(routine,message,success,progress,now()-started);
            else store.status(message);
            if(announce)toast(message);
        }
        controls=null;routine=null;cursor=null;pick=null;target=null;paused=ready=armed=false;
        marks.clear();
    }
}
