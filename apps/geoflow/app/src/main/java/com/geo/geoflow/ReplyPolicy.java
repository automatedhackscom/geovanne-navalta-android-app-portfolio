package com.geo.geoflow;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;

/** Local safety checks; reservations are made before sending a PendingIntent. */
final class ReplyPolicy {
    static final long HOUR=3_600_000L, COOLDOWN=600_000L, FRESH=120_000L, AUTO_MIN_GAP=60_000L;
    static final int MAX_HOUR=10, MAX_TRACKED=4096;
    enum Decision { ACCEPTED, STALE, DUPLICATE, CONVERSATION_WAIT, GLOBAL_WAIT, TRACKING_FULL }
    private final LinkedHashMap<String,Long> seen=new LinkedHashMap<>();
    private final LinkedHashMap<String,Long> observedAuto=new LinkedHashMap<>();
    private final LinkedHashMap<String,Long> conversations=new LinkedHashMap<>();
    private final ArrayDeque<Long> attempts=new ArrayDeque<>();
    private long lastAuto=-1,retentionCooldown=COOLDOWN;
    private void prune(long now,long cooldown){
        seen.entrySet().removeIf(e->now-e.getValue()>=HOUR);
        observedAuto.entrySet().removeIf(e->now-e.getValue()>FRESH);
        conversations.entrySet().removeIf(e->now-e.getValue()>=Math.max(HOUR,Math.max(cooldown,retentionCooldown)));
        while(!attempts.isEmpty() && now-attempts.peekFirst()>=HOUR)attempts.removeFirst();
    }
    private boolean valid(String thread,String event,long age,long now){
        return thread!=null&&!thread.isEmpty()&&event!=null&&!event.isEmpty()&&age>=0&&age<=FRESH&&now>=0;
    }
    private boolean capacity(String thread){return seen.size()<MAX_TRACKED&&(conversations.containsKey(thread)||conversations.size()<MAX_TRACKED);}
    private void markAttempt(String thread,String event,long now){
        seen.put(event,now);conversations.put(thread,now);attempts.add(now);
    }
    // Existing explicitly selected manual notification reply uses its original limits.
    boolean reserve(String thread,String event,long age,long now){
        if(!valid(thread,event,age,now))return false;
        prune(now,COOLDOWN);
        Long previous=conversations.get(thread);
        if(seen.containsKey(event)||(previous!=null&&now-previous<COOLDOWN)||
                attempts.size()>=MAX_HOUR||!capacity(thread))return false;
        markAttempt(thread,event,now);return true;
    }
    Decision reserveAuto(String thread,String event,long age,long now,long cooldown){
        if(!valid(thread,event,age,now)||cooldown<AUTO_MIN_GAP)return Decision.STALE;
        retentionCooldown=Math.max(retentionCooldown,cooldown);
        prune(now,cooldown);
        if(seen.containsKey(event)||observedAuto.containsKey(event))return Decision.DUPLICATE;
        if(observedAuto.size()>=MAX_TRACKED)return Decision.TRACKING_FULL;
        // A rate-limited notification is not queued and cannot be retried from a later update.
        observedAuto.put(event,now);
        Long previous=conversations.get(thread);
        if(previous!=null&&now-previous<cooldown)return Decision.CONVERSATION_WAIT;
        if(lastAuto>=0&&now-lastAuto<AUTO_MIN_GAP)return Decision.GLOBAL_WAIT;
        if(!capacity(thread))return Decision.TRACKING_FULL;
        markAttempt(thread,event,now);lastAuto=now;
        return Decision.ACCEPTED;
    }
    static boolean validTemplate(String s){return s!=null && !s.trim().isEmpty() && s.length()<=500;}
}
