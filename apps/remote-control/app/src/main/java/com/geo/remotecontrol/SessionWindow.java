package com.geo.remotecontrol;

/** Monotonic session limit, independent of QR lifetime and local attendance renewals. */
final class SessionWindow {
    static final long MINUTE=60_000L,HOUR=60*MINUTE,DAY=24*HOUR;
    static final long DEFAULT=30*MINUTE,MAX=7*DAY,RENEW=30*MINUTE,LOCK_GRACE=2*MINUTE;
    static boolean valid(long ms){return ms>=MINUTE&&ms<=MAX;}
    static long duration(int amount,int unit){
        if(amount<=0||unit<0||unit>2)throw new IllegalArgumentException("Invalid duration");
        long ms=amount*(unit==0?MINUTE:unit==1?HOUR:DAY);
        if(!valid(ms))throw new IllegalArgumentException("Choose 1 minute to 7 days");
        return ms;
    }
    static long deadline(long started,long now,long duration){
        if(!valid(duration)||now<started||started<0)throw new IllegalArgumentException("Invalid session window");
        return Math.min(started+MAX,now+duration);
    }
    static String format(long sec){
        sec=Math.max(0,sec);long days=sec/86400,hours=(sec/3600)%24,minutes=(sec/60)%60,seconds=sec%60;
        return (days>0?days+"d ":"")+String.format(java.util.Locale.ROOT,"%02d:%02d:%02d",hours,minutes,seconds);
    }
}
