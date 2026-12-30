package com.geo.geoflow;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Toast;
import java.util.List;

/** One finite, foreground-only media session, using the existing movable control bar. */
final class SocialSession {
    private static final String TAG="GeoFlowSocial";
    private static final long AUTO_NAV_MS=45_000L, CONFIRM_MS=120_000L, FEED_GRACE_MS=6_000L, TARGET_GRACE_MS=3_000L;
    private enum Phase { NAVIGATE, CONFIRM, WATCH, REST, RESUMED, MOVING_CONTROLS, SWIPING, RETRY_SWIPE, SETTLE }
    private final FlowService service;
    private final SocialPlan plan;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Controls controls;
    private Phase phase=Phase.NAVIGATE;
    private long started,deadline,due,navDeadline,confirmDeadline,pauseAt,seenAt,lastTabAttempt,feedMissingAt,targetMissingAt;
    private int completed,manualWindow=-1,navClicks,retries;
    private boolean running,paused,seenTarget,autoPaused,manualSwipeOnly,ended,loggedWait;
    private String status="Binubuksan…";
    private String lastWait="",confirmLabel="Feed not found\nSwipe here";
    SocialSession(FlowService service,SocialPlan plan){this.service=service;this.plan=plan;}
    private long now(){return SystemClock.elapsedRealtime();}
    void start(){
        if(!service.isUnlocked()){end("I-unlock muna ang screen.");return;}
        Intent launch=Apps.launchIntent(service,Routine.Step.open(plan.pkg,"",plan.name()));
        if(launch==null){end("Hindi naka-install ang "+plan.name()+".");return;}
        running=true;started=now();deadline=started+SocialPlan.MAX_SESSION_SECONDS*1000L;
        navDeadline=started+AUTO_NAV_MS;confirmDeadline=started+AUTO_NAV_MS+CONFIRM_MS;
        try{
            controls=new Controls(service);controls.show(false,false);
            controls.action("Swipe here");controls.label(status);
            Log.i(TAG,"START pkg="+plan.pkg+" intervals="+plan.videos+" watch="+plan.playSeconds+" pause="+plan.pauseSeconds+" resume="+plan.resumeSeconds);
            service.startActivity(launch);
            main.postDelayed(tick,350);
        }catch(RuntimeException e){Log.w(TAG,"Start failed",e);end("Hindi mabuksan ang social session.");}
    }

    // Never choose a background application. A non-focusable GeoFlow overlay can be active
    // while the target app remains the unique focused application window.
    private boolean targetOwned(AccessibilityNodeInfo n){
        return n!=null&&n.getPackageName()!=null&&plan.pkg.contentEquals(n.getPackageName());
    }
    private AccessibilityNodeInfo targetRoot(){
        AccessibilityNodeInfo root=service.getRootInActiveWindow();
        if(targetOwned(root))return root;
        if(root!=null){
            CharSequence packageName=root.getPackageName();
            boolean mayBeOwnOverlay=packageName==null||service.getPackageName().contentEquals(packageName);
            root.recycle();
            if(!mayBeOwnOverlay)return null;
        }
        List<AccessibilityWindowInfo> windows=service.getWindows();
        if(windows==null)return null;
        AccessibilityNodeInfo candidate=null;
        boolean ambiguous=false;
        try{
            for(AccessibilityWindowInfo w:windows){
                if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION||!(w.isActive()||w.isFocused()))continue;
                AccessibilityNodeInfo n=w.getRoot();
                if(!targetOwned(n)){
                    if(n!=null)n.recycle();
                    ambiguous=true;continue;
                }
                if(candidate!=null){n.recycle();ambiguous=true;}
                else candidate=n;
            }
            if(ambiguous){if(candidate!=null)candidate.recycle();return null;}
            return candidate;
        }finally{for(AccessibilityWindowInfo w:windows)w.recycle();}
    }
    private SocialNodes tree(){return new SocialNodes(targetRoot(),plan.pkg);}
    private boolean waiting(){return phase==Phase.NAVIGATE||phase==Phase.CONFIRM;}
    private boolean playbackEnabled(){return !manualSwipeOnly&&plan.pauseSeconds>0;}
    private boolean usable(SocialNodes tree){
        if(!tree.active()||tree.blocked())return false;
        return manualSwipeOnly?tree.windowId()==manualWindow:tree.hasFeed(plan.tab());
    }
    private void waitLog(String reason){
        if(!reason.equals(lastWait)||!loggedWait){Log.i(TAG,"WAIT phase="+phase+" reason="+reason+" pkg="+plan.pkg);lastWait=reason;loggedWait=true;}
    }

    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(!running)return;
            try{
                long time=now();
                if(!service.isUnlocked()||!controls.sameDisplay()){end("Nag-lock o nagbago ang screen.");return;}
                if(time>=deadline){end("Naabot ang 30-minutong limitasyon.");return;}
                if(!controls.ready()){
                    if(time-started>3000){end("Hindi makita ang Stop control.");return;}
                    main.postDelayed(this,250);return;
                }
                try(SocialNodes tree=tree()){
                    if(!tree.active()){
                        if(waiting()){
                            if(time>=confirmDeadline){end("Hindi nakumpirma ang target app. Buksan ang Reels/Shorts at subukang muli.");return;}
                            say("Buksan ang\n"+plan.tab());waitLog("target app not active");
                        }else{
                            if(targetMissingAt==0)targetMissingAt=time;
                            if(time-targetMissingAt>=TARGET_GRACE_MS){end("Nawala sa harap ang target app.");return;}
                            say("Target app\nwait…");waitLog("target temporarily unavailable");
                        }
                    }else {
                        if(targetMissingAt!=0){
                            if(!paused&&!waiting()&&phase!=Phase.SWIPING&&phase!=Phase.MOVING_CONTROLS)due+=time-targetMissingAt;
                            targetMissingAt=0;
                        }
                        if(!seenTarget){seenTarget=true;seenAt=time;Log.i(TAG,"TARGET_ACTIVE window="+tree.windowId());}
                        if(!paused)advance(tree);
                    }
                }
                if(running)main.postDelayed(this,500);
            }catch(RuntimeException e){Log.w(TAG,"Tick failed phase="+phase,e);end("Hindi masuri ang video screen. Tingnan ang huling resulta.");}
        }
    };
    private void say(String text){status=text;if(!paused&&controls!=null)controls.label(text);}
    private void confirm(String reason){
        phase=Phase.CONFIRM;paused=false;feedMissingAt=0;manualSwipeOnly=false;manualWindow=-1;
        confirmDeadline=Math.min(deadline,now()+CONFIRM_MS);loggedWait=false;
        controls.action("Swipe here");
        String r=reason.toLowerCase(java.util.Locale.ROOT);
        confirmLabel=(r.contains("pause control")?"Pause missing":r.contains("play control")||r.contains("ma-resume")?"Play manually":
                r.contains("swipe")?"Swipe blocked":"Feed not found")+"\nSwipe here";
        say(confirmLabel);
        Log.w(TAG,"CONFIRM_REQUIRED reason="+reason+" completed="+completed);
    }
    private void advance(SocialNodes tree){
        long time=now();
        if(waiting()){
            if(phase==Phase.NAVIGATE&&tree.hasFeed(plan.tab())){
                Log.i(TAG,"FEED_AUTO_CONFIRMED window="+tree.windowId());startWatch(tree);return;
            }
            if(phase==Phase.NAVIGATE&&time>=navDeadline){
                // Do not close the controls after the old 45-second detector timeout.
                confirm("Automatic feed verification timed out");return;
            }
            if(time>=confirmDeadline){end("Hindi nakumpirma ang video feed. Buksan ang Reels/Shorts at pindutin ang Swipe here.");return;}
            if(phase==Phase.NAVIGATE&&time-seenAt>=1000&&navClicks<2&&time-lastTabAttempt>=5000){
                lastTabAttempt=time;
                if(tree.clickTab(plan.tab())){navClicks++;Log.i(TAG,"TAB_CLICK count="+navClicks);}
            }
            say(phase==Phase.CONFIRM?confirmLabel:"Buksan feed\nSwipe here");waitLog(tree.diagnostic(plan.tab()));return;
        }
        if(phase==Phase.SWIPING||phase==Phase.MOVING_CONTROLS){
            if(time>=due)confirm("Walang tugon sa swipe");
            return;
        }
        if(phase==Phase.RETRY_SWIPE){
            if(time<due)return;
            if(!usable(tree)){confirm("Hindi ligtas ang swipe retry");return;}
            swipe();return;
        }
        if(phase==Phase.SETTLE&&time<due)return;
        if(!usable(tree)){
            if(feedMissingAt==0)feedMissingAt=time;
            if(time-feedMissingAt>=FEED_GRACE_MS){
                confirm("Nagbago o hindi na makumpirma ang video feed");return;
            }
            say("Feed check\nwait…");waitLog(tree.diagnostic(plan.tab()));return;
        }
        if(feedMissingAt!=0){
            if(phase!=Phase.SETTLE)due+=time-feedMissingAt;
            feedMissingAt=0;
        }
        if(phase==Phase.SETTLE){startWatch(tree);return;}
        int remaining=(int)Math.max(0,(due-time+999)/1000);
        if(remaining>0){
            say((phase==Phase.REST?"Video pause":phase==Phase.RESUMED?"Video resumed":"Video "+(completed+1)+"/"+plan.videos)+"\n"+remaining+" s");return;
        }
        if(phase==Phase.WATCH&&playbackEnabled()){
            if(!tree.hasPlayback(true)||!tree.clickPlayback(true)){
                confirm("Walang makilalang Pause control; swipe-only is available");return;
            }
            autoPaused=true;phase=Phase.REST;due=time+plan.pauseSeconds*1000L;
            say("Video pause\n"+plan.pauseSeconds+" s");return;
        }
        if(phase==Phase.REST){
            if(!tree.hasPlayback(false)||!tree.clickPlayback(false)){
                confirm("Walang makilalang Play control. I-play muna nang mano-mano.");return;
            }
            autoPaused=false;phase=Phase.RESUMED;due=time+plan.resumeSeconds*1000L;
            say("Video resumed\n"+plan.resumeSeconds+" s");return;
        }
        completed++;
        if(completed>=plan.videos){end("Tapos · "+plan.name()+" · "+completed+" video intervals.");return;}
        retries=0;swipe();
    }
    private void startWatch(SocialNodes tree){
        if(playbackEnabled()&&tree.hasPlayback(false)&&!tree.hasPlayback(true)){
            if(!tree.clickPlayback(false)){confirm("Hindi ma-play ang video");return;}
        }
        phase=Phase.WATCH;feedMissingAt=0;due=now()+plan.playSeconds*1000L;
        controls.action("Pause");
        say("Video "+(completed+1)+"/"+plan.videos+"\n"+plan.playSeconds+" s");
    }

    private boolean safePath(int x,int y,int y2){
        AccessibilityNodeInfo root=targetRoot();
        if(root==null)return false;
        Rect r=new Rect();int id;
        try{
            id=root.getWindowId();root.getBoundsInScreen(r);
            if(!r.contains(x,y)||!r.contains(x,y2))return false;
            if(manualSwipeOnly&&id!=manualWindow)return false;
        }finally{root.recycle();}
        List<AccessibilityWindowInfo> windows=service.getWindows();
        if(windows==null)return false;
        try{
            for(AccessibilityWindowInfo w:windows){
                if(w.getType()==AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY)continue;
                if(w.getId()==id&&w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION&&(w.isActive()||w.isFocused()))return true;
                w.getBoundsInScreen(r);
                if(Controls.crosses(r,x,y,x,y2))return false;
            }
        }finally{for(AccessibilityWindowInfo w:windows)w.recycle();}
        return false;
    }
    private int[] swipeCoordinates(){
        AccessibilityNodeInfo root=targetRoot();
        if(root==null)return null;
        Rect r=new Rect();
        try{root.getBoundsInScreen(r);}finally{root.recycle();}
        Point p=controls.display();
        if(!r.intersect(0,0,p.x,p.y)||r.width()<p.x/2||r.height()<p.y/2)return null;
        return new int[]{r.centerX(),r.top+(int)(r.height()*.76),r.top+(int)(r.height()*.24)};
    }
    private void swipe(){
        int[] path=swipeCoordinates();
        if(path==null||!safePath(path[0],path[1],path[2])){confirm("May nakaharang sa swipe o hindi aktibo ang buong window");return;}
        int x=path[0],y=path[1],y2=path[2];
        if(controls.moveAway(x,y,x,y2)){
            phase=Phase.MOVING_CONTROLS;due=now()+2500;
            main.postDelayed(()->{
                if(running&&phase==Phase.MOVING_CONTROLS){
                    if(paused){phase=Phase.RETRY_SWIPE;due=pauseAt+300;return;}
                    try(SocialNodes tree=tree()){
                        if(!service.isUnlocked()||!controls.sameDisplay()||!controls.ready()||!usable(tree)||
                                !safePath(x,y,y2)||controls.moveAway(x,y,x,y2)){confirm("Hindi ligtas ang swipe matapos ilipat ang controls");return;}
                        dispatch(x,y,y2);
                    }catch(RuntimeException ex){Log.w(TAG,"Move controls failed",ex);confirm("Hindi naisagawa ang swipe");}
                }
            },300);return;
        }
        dispatch(x,y,y2);
    }
    private void dispatch(int x,int y,int y2){
        if(!running||paused||!service.isUnlocked()||!controls.sameDisplay()||!controls.ready()||!safePath(x,y,y2)){
            confirm("Hindi ligtas ang dispatch");return;
        }
        phase=Phase.SWIPING;due=now()+5000;say("Susunod…");
        Path path=new Path();path.moveTo(x,y);path.lineTo(x,y2);
        GestureDescription g=new GestureDescription.Builder().addStroke(
                new GestureDescription.StrokeDescription(path,0,380)).build();
        Log.i(TAG,"SWIPE_REQUEST interval="+completed+" mode="+(manualSwipeOnly?"manual-swipe":"auto"));
        boolean accepted=service.dispatchGesture(g,new AccessibilityService.GestureResultCallback(){
            @Override public void onCompleted(GestureDescription gesture){
                if(running&&phase==Phase.SWIPING){Log.i(TAG,"SWIPE_COMPLETED interval="+completed);phase=Phase.SETTLE;due=(paused?pauseAt:now())+1200;}
            }
            @Override public void onCancelled(GestureDescription gesture){
                if(running&&phase==Phase.SWIPING)confirm("Nakansela ang swipe. Tiyakin ang video feed.");
            }
        },main);
        if(!accepted&&running&&phase==Phase.SWIPING){
            if(retries++<1){phase=Phase.RETRY_SWIPE;due=now()+800;Log.w(TAG,"SWIPE_REJECTED retry=1");}
            else confirm("Tinanggihan ng Android ang swipe nang dalawang beses");
        }
    }
    void toggle(){
        if(!running)return;
        try{toggleInternal();}
        catch(RuntimeException e){
            Log.w(TAG,"Overlay control failed",e);
            if(running)confirm("Hindi masuri ang video control");
        }
    }
    private void toggleInternal(){
        // Explicit user confirmation, not automatic bypass of feed verification.
        if(waiting()){
            try(SocialNodes tree=tree()){
                if(!tree.active()||tree.blocked()||tree.windowId()<0){
                    say("Buksan feed\nSwipe here");waitLog("manual confirmation rejected: target/obstruction");return;
                }
                int[] path=swipeCoordinates();
                if(path==null||!safePath(path[0],path[1],path[2])){
                    say("Isara dialog\nSwipe here");waitLog("manual confirmation rejected: blocked path");return;
                }
                manualSwipeOnly=true;manualWindow=tree.windowId();autoPaused=false;paused=false;
                Log.i(TAG,"FEED_USER_CONFIRMED swipe-only window="+manualWindow);
                startWatch(tree);
            }catch(RuntimeException ex){Log.w(TAG,"Manual confirmation failed",ex);say("Subukan muli\nSwipe here");}
            return;
        }
        if(paused){
            long delta=now()-pauseAt;
            due+=delta;paused=false;
            controls.action("Pause");controls.label(status);
            if(autoPaused&&(phase==Phase.WATCH||phase==Phase.RESUMED)){
                try(SocialNodes tree=tree()){
                    if(!usable(tree)||!tree.clickPlayback(false)){confirm("Hindi ma-resume ang video");return;}
                    autoPaused=false;
                }
            }
        }else{
            paused=true;pauseAt=now();controls.action("Resume");controls.label("Timer paused");
            if(!manualSwipeOnly&&(phase==Phase.WATCH||phase==Phase.RESUMED)){
                try(SocialNodes tree=tree()){
                    if(usable(tree)&&tree.hasPlayback(true)&&tree.clickPlayback(true)){
                        autoPaused=true;controls.label("Video paused");
                    }
                }
            }
        }
    }
    void end(String message){
        if(ended)return;ended=true;
        Log.i(TAG,"END pkg="+plan.pkg+" phase="+phase+" completed="+completed+"/"+plan.videos+" elapsedMs="+(started==0?0:now()-started)+" reason="+message);
        running=false;main.removeCallbacksAndMessages(null);
        if(controls!=null){controls.close();controls=null;}
        service.socialEnded(this);
        new Store(service).recordSocial(plan.name(),message,completed>=plan.videos,completed+"/"+plan.videos+" intervals",started==0?0:now()-started);
        Toast.makeText(service,message,Toast.LENGTH_LONG).show();
    }
}
