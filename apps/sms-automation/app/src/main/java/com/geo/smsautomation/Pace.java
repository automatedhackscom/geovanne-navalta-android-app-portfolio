package com.geo.smsautomation;

/** User preferences; fixed outer ceilings remain in force. Rates count recipient attempts. */
final class Pace {
    static final int MIN_SECONDS=15, MAX_SECONDS=3600, MAX_MINUTE=4;
    final int seconds, minute, hour, day, batch;
    final boolean paused, motion, haptic;
    Pace(int seconds,int minute,int hour,int day,int batch,boolean paused,boolean motion,boolean haptic){
        this.seconds=clamp(seconds,MIN_SECONDS,MAX_SECONDS);
        this.minute=clamp(minute,1,MAX_MINUTE);
        this.hour=clamp(hour,1,Rules.MAX_HOUR);
        this.day=clamp(day,1,Rules.MAX_DAY);
        this.batch=clamp(batch,1,Rules.MAX_BATCH);
        this.paused=paused;this.motion=motion;this.haptic=haptic;
    }
    static int clamp(int v,int min,int max){return Math.max(min,Math.min(max,v));}
    long gap(){return seconds*1000L;}
    String summary(){return "At least "+seconds+"s between recipients • "+minute+"/min • "+hour+"/hour • "+day+"/24h • "+batch+"/batch";}
}
