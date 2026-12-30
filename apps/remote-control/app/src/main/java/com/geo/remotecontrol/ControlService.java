package com.geo.remotecontrol;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.InputMethod;
import android.view.inputmethod.EditorInfo;
import android.text.InputType;
import android.os.Build;
import android.content.ComponentName;
import android.provider.Settings;
import android.content.Intent;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Optional attended input, restricted to the locally selected application set.
 * No UI tree access, key logging, credential entry, automation, or remote enablement.
 * The OS and the human owner retain authority over screen lock and permissions.
 */
public final class ControlService extends AccessibilityService {
    private static volatile ControlService instance;
    private volatile String foreground="";
    private volatile long foregroundChanged;
    private volatile boolean textEnabled,editorSafe;
    private volatile String editorPackage="";
    private final Handler main=new Handler(Looper.getMainLooper());

    static boolean enabled(){return instance!=null;}
    @Override protected void onServiceConnected(){foreground="";foregroundChanged=SystemClock.elapsedRealtime();instance=this;}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(event!=null&&event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
            String next=event.getPackageName()==null?"":event.getPackageName().toString();
            if(!next.equals(foreground)){
                foregroundChanged=SystemClock.elapsedRealtime();foreground=next;
                ShareService owner=ShareService.current;if(owner!=null&&owner.controlRequested())owner.scopeChanged();
            }
        }
    }
    @Override public void onInterrupt(){revoke("Accessibility interrupted; control ended.");}
    @Override public boolean onUnbind(Intent intent){revoke("Accessibility disabled; control ended.");return super.onUnbind(intent);}
    @Override public void onDestroy(){revoke("Accessibility service stopped.");super.onDestroy();}
    private void revoke(String reason){
        foreground="";editorPackage="";editorSafe=false;textEnabled=false;
        if(instance==this){
            instance=null;
            ShareService owner=ShareService.current;
            if(owner!=null&&owner.controlRequested())owner.end(reason);
        }
    }

    // Additional defense in depth; the real gate is the exact, locally selected package.
    // This list is NOT a comprehensive identification of sensitive applications.
    static boolean eligible(String pkg,String own){
        if(pkg==null||pkg.isEmpty()||pkg.equals(own))return false;
        String p=pkg.toLowerCase(Locale.ROOT);
        if(p.equals("android")||p.startsWith("com.android.settings")||p.startsWith("com.android.systemui")
                ||p.contains("permission")||p.contains("settings")||p.contains("packageinstaller")||p.contains("credential")
                ||p.contains("biometric")||p.contains("security")||p.contains("knox")||p.contains("launcher")
                ||p.contains("wallet")||p.contains("bank")||p.contains("password")||p.contains("authenticator")
                ||p.contains("installer")||p.contains("vending")||p.contains("inputmethod")
                ||p.contains("pay")||p.contains("devicepolicy"))return false;
        return true;
    }
    static int scopeState(ShareService owner){
        ControlService s=instance;
        if(s==null)return Protocol.INPUT_SERVICE;
        return eligible(s.foreground,s.getPackageName())&&owner.permitsApp(s.foreground)
                ?Protocol.INPUT_OK:Protocol.INPUT_SCOPE;
    }
    static void setTextEnabled(boolean enable){
        ControlService s=instance;
        if(s==null||Build.VERSION.SDK_INT<33)return;
        if(Looper.myLooper()!=Looper.getMainLooper()){s.main.post(()->setTextEnabled(enable));return;}
        s.textEnabled=enable;
        if(!enable){s.editorSafe=false;s.editorPackage="";}
        try{
            AccessibilityServiceInfo info=s.getServiceInfo();if(info==null){s.textEnabled=false;return;}
            if(enable)info.flags|=AccessibilityServiceInfo.FLAG_INPUT_METHOD_EDITOR;
            else info.flags&=~AccessibilityServiceInfo.FLAG_INPUT_METHOD_EDITOR;
            s.setServiceInfo(info);
        }catch(RuntimeException e){s.textEnabled=false;s.editorSafe=false;}
    }
    @Override @android.annotation.TargetApi(33)
    public InputMethod onCreateInputMethod(){return new EditorBridge(this);}
    @android.annotation.TargetApi(33)
    private static final class EditorBridge extends InputMethod {
        private final ControlService service;
        EditorBridge(ControlService s){super(s);service=s;}
        @Override public void onStartInput(EditorInfo info,boolean restarting){service.editorChanged(info);}
        @Override public void onFinishInput(){service.editorChanged(null);}
    }
    private void editorChanged(EditorInfo info){
        editorSafe=false;editorPackage=info==null||info.packageName==null?"":info.packageName;
        if(textEnabled&&info!=null)editorSafe=ordinaryEditor(info);
        ShareService owner=ShareService.current;
        if(owner!=null&&owner.controlRequested())owner.scopeChanged();
    }
    private static boolean ordinaryEditor(EditorInfo info){
        if(info==null||info.packageName==null)return false;
        int type=info.inputType,variation=type&InputType.TYPE_MASK_VARIATION;
        // Only normal text editors. Unknown, numeric/PIN, password and no-learning fields denied.
        if((type&InputType.TYPE_MASK_CLASS)!=InputType.TYPE_CLASS_TEXT
                ||(info.imeOptions&EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)!=0)return false;
        return variation==InputType.TYPE_TEXT_VARIATION_NORMAL
                ||variation==InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE
                ||variation==InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE;
    }
    private boolean foregroundForEditor(String pkg){
        if(pkg.equals(foreground))return true;
        // An IME can be the visible window while the platform still binds the editor to the app.
        // Never allow a system dialog, launcher, or unrelated foreground window.
        try{
            String ime=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
            ComponentName component=ime==null?null:ComponentName.unflattenFromString(ime);
            return component!=null&&component.getPackageName().equals(foreground);
        }catch(RuntimeException e){return false;}
    }
    static boolean textScope(ShareService owner){
        ControlService s=instance;
        return s!=null&&Build.VERSION.SDK_INT>=33&&s.textEnabled&&s.editorSafe
                &&owner.permitsApp(s.editorPackage)&&s.foregroundForEditor(s.editorPackage);
    }
    static void executeText(ShareService owner,byte[] data,int expectedEpoch,Consumer<Integer> callback){
        ControlService s=instance;
        if(s==null||Build.VERSION.SDK_INT<33){callback.accept(Protocol.INPUT_TEXT_UNAVAILABLE);return;}
        long submitted=SystemClock.elapsedRealtime();
        s.main.post(()->{
            if(SystemClock.elapsedRealtime()-submitted>500){callback.accept(Protocol.INPUT_BUSY);return;}
            int state=expectedEpoch==owner.inputEpoch()?owner.textReadiness():Protocol.INPUT_SCOPE;
            if(state!=Protocol.INPUT_OK){callback.accept(state);return;}
            callback.accept(s.commitApprovedText(owner,data,expectedEpoch));
        });
    }
    @android.annotation.TargetApi(33)
    private int commitApprovedText(ShareService owner,byte[] data,int expectedEpoch){
        try{
            if(!Protocol.validPayload(Protocol.TEXT_INPUT,data)||expectedEpoch!=owner.inputEpoch()||owner.textReadiness()!=Protocol.INPUT_OK)
                return Protocol.INPUT_TEXT_UNAVAILABLE;
            InputMethod method=getInputMethod();
            if(method==null||!method.getCurrentInputStarted())return Protocol.INPUT_TEXT_UNAVAILABLE;
            EditorInfo info=method.getCurrentInputEditorInfo();
            if(!ordinaryEditor(info)||!info.packageName.equals(editorPackage)||!owner.permitsApp(info.packageName)||!foregroundForEditor(info.packageName))
                return Protocol.INPUT_TEXT_UNAVAILABLE;
            InputMethod.AccessibilityInputConnection connection=method.getCurrentInputConnection();
            if(connection==null)return Protocol.INPUT_TEXT_UNAVAILABLE;
            // No surrounding-text/UI reads, clipboard, key events, or editor submission actions.
            int op=data[4]&255;
            if(op==0){
                String value=Protocol.decodeText(data);
                if(value==null||(value.indexOf('\n')>=0&&(info.inputType&InputType.TYPE_TEXT_FLAG_MULTI_LINE)==0))
                    return Protocol.INPUT_INVALID;
                connection.commitText(value,1,null);
            }else if(op==1)connection.deleteSurroundingText(1,0);
            else if(op==2)connection.deleteSurroundingText(0,1);
            else return Protocol.INPUT_INVALID;
            return Protocol.INPUT_OK; // dispatched, not proof of editor acceptance
        }catch(RuntimeException e){return Protocol.INPUT_CANCELLED;}
    }
    static void launchApproved(ShareService owner,int index,int expectedEpoch,Consumer<Integer> callback){
        ControlService s=instance;
        if(s==null){callback.accept(Protocol.INPUT_SERVICE);return;}
        long submitted=SystemClock.elapsedRealtime();
        s.main.post(()->{
            if(SystemClock.elapsedRealtime()-submitted>500){callback.accept(Protocol.INPUT_BUSY);return;}
            int state=expectedEpoch==owner.inputEpoch()?owner.controlReadiness():Protocol.INPUT_SCOPE;
            if(state!=Protocol.INPUT_OK){callback.accept(state);return;}
            String pkg=owner.approvedAtIndex(index);
            if(pkg==null||!owner.permitsApp(pkg)){callback.accept(Protocol.INPUT_SCOPE);return;}
            try{
                Intent launch=s.getPackageManager().getLaunchIntentForPackage(pkg);
                if(launch==null||launch.getComponent()==null||!pkg.equals(launch.getComponent().getPackageName())){
                    callback.accept(Protocol.INPUT_SCOPE);return;
                }
                if(expectedEpoch!=owner.inputEpoch()||owner.controlReadiness()!=Protocol.INPUT_OK){
                    callback.accept(Protocol.INPUT_SCOPE);return;
                }
                owner.scopeChanged(); // no old queued touches may follow the app transition
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                s.startActivity(launch);
                callback.accept(Protocol.INPUT_OK); // request dispatched; readiness confirms actual foreground
            }catch(RuntimeException e){callback.accept(Protocol.INPUT_CANCELLED);}
        });
    }
    static long scopeChangedAt(){ControlService s=instance;return s==null?Long.MAX_VALUE:s.foregroundChanged;}
    static void execute(ShareService owner,Protocol.Gesture gesture,int nav,boolean doubleTap,int expectedEpoch,Consumer<Integer> callback){
        ControlService s=instance;
        if(s==null){callback.accept(Protocol.INPUT_SERVICE);return;}
        long submitted=SystemClock.elapsedRealtime();
        java.util.concurrent.atomic.AtomicBoolean completed=new java.util.concurrent.atomic.AtomicBoolean();
        Consumer<Integer> finish=code->{if(completed.compareAndSet(false,true))callback.accept(code);};
        s.main.post(()->{
            int state=expectedEpoch==owner.inputEpoch()?owner.controlReadiness():Protocol.INPUT_SCOPE;
            if(SystemClock.elapsedRealtime()-submitted>500){finish.accept(Protocol.INPUT_BUSY);return;}
            if(state!=Protocol.INPUT_OK){finish.accept(state);return;}
            try{
                if(nav!=0){
                    // Only Back/Home while the owner-approved app is in front.
                    if(nav!=1&&nav!=2){finish.accept(Protocol.INPUT_INVALID);return;}
                    finish.accept(s.performGlobalAction(nav==1?GLOBAL_ACTION_BACK:GLOBAL_ACTION_HOME)?Protocol.INPUT_OK:Protocol.INPUT_CANCELLED);
                    return;
                }
                if(gesture==null||!gesture.valid()||(doubleTap&&(!gesture.stationary()||gesture.millis()!=70))){
                    finish.accept(Protocol.INPUT_INVALID);return;
                }
                int[] size=owner.displaySize();
                if(size[0]<1||size[1]<1){finish.accept(Protocol.INPUT_SCREEN);return;}
                Path path=new Path();
                path.moveTo(gesture.x1()*(size[0]-1),gesture.y1()*(size[1]-1));
                if(!gesture.stationary())path.lineTo(gesture.x2()*(size[0]-1),gesture.y2()*(size[1]-1));
                state=expectedEpoch==owner.inputEpoch()?owner.controlReadiness():Protocol.INPUT_SCOPE;
                if(state!=Protocol.INPUT_OK){finish.accept(state);return;}
                GestureDescription description=new GestureDescription.Builder().addStroke(
                        new GestureDescription.StrokeDescription(path,0,gesture.millis())).build();
                long scopeAt=scopeChangedAt();
                boolean dispatched=s.dispatchGesture(description,new GestureResultCallback(){
                    @Override public void onCompleted(GestureDescription d){
                        if(!doubleTap){finish.accept(Protocol.INPUT_OK);return;}
                        // The second tap is conditional: never follow the first into another app.
                        s.main.postDelayed(()->{
                            int next=expectedEpoch==owner.inputEpoch()?owner.controlReadiness():Protocol.INPUT_SCOPE;
                            if(next!=Protocol.INPUT_OK||scopeChangedAt()!=scopeAt){
                                finish.accept(next==Protocol.INPUT_OK?Protocol.INPUT_SCOPE:next);return;
                            }
                            try{
                                boolean second=s.dispatchGesture(description,new GestureResultCallback(){
                                    @Override public void onCompleted(GestureDescription ignored){finish.accept(Protocol.INPUT_OK);}
                                    @Override public void onCancelled(GestureDescription ignored){finish.accept(Protocol.INPUT_CANCELLED);}
                                },s.main);
                                if(!second)finish.accept(Protocol.INPUT_CANCELLED);
                            }catch(RuntimeException e){finish.accept(Protocol.INPUT_CANCELLED);}
                        },65);
                    }
                    @Override public void onCancelled(GestureDescription d){finish.accept(Protocol.INPUT_CANCELLED);}
                },s.main);
                if(!dispatched)finish.accept(Protocol.INPUT_CANCELLED);
            }catch(RuntimeException e){finish.accept(Protocol.INPUT_CANCELLED);}
        });
    }
}
