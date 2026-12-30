package com.geo.autocaller;

import android.app.role.RoleManager;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telecom.Call;
import android.telecom.TelecomManager;
import android.telephony.PhoneNumberUtils;
import java.util.*;

/** All state is accessed on the main looper. No automatic restart after process death. */
final class CallEngine {
    static final CallEngine I = new CallEngine();
    static final int MAX_SESSION = 100;
    static Bundle speakerExtras() {
        Bundle extras = new Bundle();
        extras.putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true);
        return extras;
    }
    static final class Contact {
        final String name, number;
        Contact(String n, String p) { name=n; number=p; }
        public String toString() { return name + "  •  " + number; }
    }
    final Handler h = new Handler(Looper.getMainLooper());
    final LinkedHashMap<Call,Integer> calls = new LinkedHashMap<>();
    final ArrayDeque<Contact> queue = new ArrayDeque<>();
    final ArrayDeque<String> log = new ArrayDeque<>();
    Context ctx;
    Runnable observer;
    GeoInCallService service;
    SessionService sessionService;
    boolean launching, backgroundEnabled;
    boolean busy() { return launching || running; }
    boolean canContinue() { return sessionService != null && sessionService.ready() && (backgroundEnabled || (foreground && !ctx.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked())) && hasRole(); }
    boolean foreground, running, answered, timeoutFired, waitingForRemoval;
    Call tracked;
    Contact pending;
    int seconds = 20, nextId = 100, total, attempted;
    long deadline;
    String status="Ready";
    private final Runnable attachTimeout = () -> {
        if (pending != null && tracked == null) stop("Call was not confirmed by Telecom. Queue stopped.");
    };
    private final Runnable next = () -> placeNext();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Call c=tracked;
            if (!running || c==null || answered || timeoutFired || deadline==0) return;
            if (!hasRole()) { stop("Default Phone app changed; automation stopped"); return; }
            int s=c.getState();
            if (s==Call.STATE_ACTIVE || s==Call.STATE_HOLDING) { connected(); return; }
            if (s==Call.STATE_DISCONNECTED || s==Call.STATE_DISCONNECTING) { deadline=0; changed(); return; }
            if (SystemClock.elapsedRealtime()>=deadline) {
                // Recheck the latest Telecom state immediately before disconnecting.
                if (s==Call.STATE_DIALING || s==Call.STATE_CONNECTING || s==Call.STATE_SELECT_PHONE_ACCOUNT || s==Call.STATE_NEW) {
                    timeoutFired=true; deadline=0; status="No answer — ending call";
                    addLog(pending.name+": timeout reached");
                    try {c.disconnect();} catch(RuntimeException ex){stop("Telecom rejected disconnect; automation stopped");return;}
                    h.postDelayed(removalWatch,10000);
                } else { stop("Unexpected call state; no automatic disconnect."); }
                changed(); return;
            }
            changed(); if(running && tracked==c && deadline>0)h.postDelayed(this,250);
        }
    };
    private final Runnable removalWatch = () -> {
        if (tracked != null && timeoutFired) stop("Telecom did not confirm disconnect. Queue stopped.");
    };
    void init(Context c) { ctx=c.getApplicationContext(); }
    boolean hasRole() { return ctx!=null && ctx.getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_DIALER); }
    boolean validNumber(String number) {
        if (number==null) return false;
        // Exclude service codes, extensions, and short/emergency numbers from automatic dialing.
        if (!number.matches("[+0-9(). \\-]+")) return false;
        String n=PhoneNumberUtils.normalizeNumber(number);
        if (!n.matches("\\+?[0-9]{7,15}")) return false;
        return !PhoneNumberUtils.isEmergencyNumber(n);
    }
    void start(List<Contact> selection,int timeout) {
        if (running || !calls.isEmpty() || !canContinue()) { status="Cannot start while another call is present or dialer access is unavailable."; changed(); return; }
        queue.clear(); Set<String> unique=new HashSet<>();
        for(Contact c:selection) {
            if(queue.size() >= MAX_SESSION) break;
            if(validNumber(c.number) && unique.add(PhoneNumberUtils.normalizeNumber(c.number))) queue.add(c);
        }
        if(queue.isEmpty()) { status="No eligible phone numbers selected."; changed(); return; }
        seconds=Math.max(5,Math.min(120,timeout)); total=queue.size(); attempted=0; running=true; answered=false; timeoutFired=false; waitingForRemoval=false;
        addLog("Session started: "+total+" contact(s), "+seconds+" seconds"); placeNext();
    }
    private void placeNext() {
        if(!running) return;
        if(!canContinue() || !calls.isEmpty()) { stop("Queue stopped: background access unavailable, dialer changed, or another call exists."); return; }
        pending=queue.poll(); tracked=null; answered=false; timeoutFired=false; waitingForRemoval=false; deadline=0;
        if(pending==null) { stop("Queue completed"); return; }
        attempted++; status="Calling "+pending.name+" ("+attempted+"/"+total+")"; addLog(status); changed();
        if(!running || pending==null)return; // Notification/role checks may stop the session during refresh.
        try {
            ctx.getSystemService(TelecomManager.class).placeCall(Uri.fromParts("tel",PhoneNumberUtils.normalizeNumber(pending.number),null),speakerExtras());
            h.postDelayed(attachTimeout,15000);
        } catch(RuntimeException e) { stop("Unable to place call: "+e.getClass().getSimpleName()); }
    }
    void onAdded(Call c) {
        calls.put(c,nextId++);
        if(running && pending!=null && tracked==null) {
            Uri handle=c.getDetails().getHandle();
            String actual=handle==null?"":handle.getSchemeSpecificPart();
            if(c.getDetails().getCallDirection()==Call.Details.DIRECTION_OUTGOING && PhoneNumberUtils.compare(actual,pending.number)) {
                tracked=c; h.removeCallbacks(attachTimeout); onState(c);
            } else { stop("A different call appeared. Queue stopped without ending it."); }
        } else if(running && c!=tracked) { stop("Another call appeared. Queue stopped."); }
        changed();
    }
    void onState(Call c) {
        if(c==tracked && running) {
            int s=c.getState();
            if(s==Call.STATE_ACTIVE || s==Call.STATE_HOLDING) connected();
            else if(!answered && !timeoutFired && (s==Call.STATE_DIALING || s==Call.STATE_CONNECTING)) {
                if(deadline==0) { deadline=SystemClock.elapsedRealtime()+seconds*1000L; h.removeCallbacks(tick); h.post(tick); }
            } else if(s==Call.STATE_SELECT_PHONE_ACCOUNT) { // No countdown while user chooses SIM.
                deadline=0; h.removeCallbacks(tick); status="Select SIM to continue";
            } else if(s==Call.STATE_DISCONNECTED || s==Call.STATE_DISCONNECTING) { deadline=0; h.removeCallbacks(tick); }
        }
        changed();
    }
    private void connected() {
        if(answered) return;
        answered=true; deadline=0; h.removeCallbacks(tick); h.removeCallbacks(removalWatch); queue.clear();
        status="Answered — timer cancelled; queue stopped"; addLog(pending.name+": connected"); changed();
    }
    void onRemoved(Call c) {
        calls.remove(c);
        if(c==tracked) {
            h.removeCallbacks(tick); h.removeCallbacks(removalWatch); deadline=0;
            boolean continueQueue=running && timeoutFired && !answered && canContinue() && !queue.isEmpty();
            String name=pending==null?"Call":pending.name;
            if(!timeoutFired && !answered) addLog(name+": ended before timeout");
            tracked=null; pending=null;
            if(continueQueue) { waitingForRemoval=true; status="Next selected contact in 5 seconds"; h.postDelayed(next,5000); }
            else stop(answered?"Answered call ended; session finished":(timeoutFired?"Timeout complete; session finished":"Call ended; session stopped"));
        }
        changed();
    }
    void stop(String why) {
        running=false; launching=false; queue.clear(); pending=null; tracked=null; deadline=0; waitingForRemoval=false;
        h.removeCallbacks(tick); h.removeCallbacks(next); h.removeCallbacks(attachTimeout); h.removeCallbacks(removalWatch);
        status=why; addLog(why); changed();
    }
    void stopAndEnd() {
        Call c=tracked; stop("Stopped by user"); if(c!=null && c.getState()!=Call.STATE_DISCONNECTED) {try{c.disconnect();}catch(RuntimeException ex){status="Automation stopped; use the call controls to end the current call";addLog(status);changed();}}
    }
    void foreground(boolean value) {
        foreground=value;
        // Only an explicitly confirmed session with background mode may dial after leaving the UI.
        if(!value && running && waitingForRemoval && !backgroundEnabled) stop("Queue stopped because app was hidden");
    }
    void addLog(String s) { log.addFirst(s); while(log.size()>25) log.removeLast(); }
    void changed() { if(sessionService!=null) sessionService.refresh(); if(observer!=null) observer.run(); }
    Call primary() {
        for(Call c:calls.keySet()) if(c.getState()==Call.STATE_RINGING) return c;
        for(Call c:calls.keySet()) if(c.getState()==Call.STATE_ACTIVE) return c;
        for(Call c:calls.keySet()) return c;
        return null;
    }
    Call byId(int id) { for(Map.Entry<Call,Integer> e:calls.entrySet()) if(e.getValue()==id) return e.getKey(); return null; }
    long remaining() { return deadline==0?0:Math.max(0,(deadline-SystemClock.elapsedRealtime()+999)/1000); }
    static String state(Call c) {
        switch(c.getState()) {
            case Call.STATE_RINGING:return "Incoming call"; case Call.STATE_ACTIVE:return "Connected"; case Call.STATE_HOLDING:return "On hold";
            case Call.STATE_DIALING:return "Dialing"; case Call.STATE_CONNECTING:return "Connecting"; case Call.STATE_SELECT_PHONE_ACCOUNT:return "Choose SIM";
            case Call.STATE_DISCONNECTING:return "Ending"; case Call.STATE_DISCONNECTED:return "Ended"; default:return "Call in progress";
        }
    }
    static String number(Call c) { Uri u=c.getDetails().getHandle(); return u==null?"Unknown number":u.getSchemeSpecificPart(); }
}
