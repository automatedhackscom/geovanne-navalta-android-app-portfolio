package com.geo.smartflashlight;

import java.util.ArrayList;
import java.util.List;

/** Pure Java automation logic. Times are monotonic milliseconds except daily clock minutes. */
public final class Engine {
    public static final int MANUAL=0, DARK=1, SCHEDULE=2, COUNTDOWN=3, BLINK=4,
            SOS=5, SHAKE=6, MOTION=7, COMBINED=8, RULES=9;
    public static final String[] MODES = {"Manual", "Darkness sensor", "Daily schedule",
            "Countdown", "Blink", "SOS", "Shake to toggle", "Motion activation",
            "Schedule + darkness", "Custom rules"};
    public static final class Rule {
        public boolean time, dark, motion;
        public int start=1080, end=360, minBattery=15;
        public boolean on=true;
        public String encode() {
            return (time?1:0)+","+(dark?1:0)+","+(motion?1:0)+","+start+","+end+","+minBattery+","+(on?1:0);
        }
        public static Rule decode(String value) {
            String[] a=value.split(",");
            if(a.length!=7) throw new IllegalArgumentException("Invalid rule");
            Rule r=new Rule();
            r.time="1".equals(a[0]); r.dark="1".equals(a[1]); r.motion="1".equals(a[2]);
            r.start=clamp(Integer.parseInt(a[3]),0,1439);
            r.end=clamp(Integer.parseInt(a[4]),0,1439);
            r.minBattery=clamp(Integer.parseInt(a[5]),0,100);
            r.on="1".equals(a[6]); return r;
        }
        public boolean matches(int minute, boolean isDark, boolean moving, int battery) {
            return battery>=minBattery && (!time || inWindow(minute,start,end))
                    && (!dark || isDark) && (!motion || moving);
        }
    }
    public static final class Config {
        public int mode=MANUAL, low=10, high=80, enterDelay=3, exitDelay=5,
                start=1080, end=360, onSeconds=2, offSeconds=2, motionSeconds=20,
                brightness=80, minimumBattery=15, shakeSensitivity=18;
        public long timerSeconds=0;
        public boolean keepAwake=true, resumeReminder=true;
        public final List<Rule> rules=new ArrayList<>();
        public boolean needsLight() {
            if(mode==DARK || mode==COMBINED) return true;
            if(mode==RULES) for(Rule r:rules) if(r.dark) return true;
            return false;
        }
        public boolean needsMotion() {
            if(mode==SHAKE || mode==MOTION) return true;
            if(mode==RULES) for(Rule r:rules) if(r.motion) return true;
            return false;
        }
    }
    public static int clamp(int x,int a,int b){return Math.max(a,Math.min(b,x));}
    public static boolean inWindow(int minute,int start,int end) {
        if(start==end) return false;
        return start<end ? minute>=start && minute<end : minute>=start || minute<end;
    }
    private final Config c;
    private final long started;
    private boolean dark, motionToggled;
    private long candidateSince=-1, lastDarkChange=-1, lastShake=-10000, movingUntil=-1;
    private float lux=Float.NaN;
    public Engine(Config c,long started) {this.c=c;this.started=started;}
    public void light(float value,long now) {
        if(Float.isNaN(value) || Float.isInfinite(value) || value<0) return;
        lux=value; advanceLight(now);
    }
    public void advanceLight(long now) {
        if(Float.isNaN(lux)) return;
        boolean wantsChange=dark ? lux>=c.high : lux<=c.low;
        if(!wantsChange){candidateSince=-1;return;}
        // Hysteresis plus minimum dwell suppresses short reflections and rapid cycling.
        if(lastDarkChange>=0 && now-lastDarkChange<8000){candidateSince=-1;return;}
        if(candidateSince<0)candidateSince=now;
        long delay=(dark?c.exitDelay:c.enterDelay)*1000L;
        if(now-candidateSince>=delay){dark=!dark;lastDarkChange=now;candidateSince=-1;}
    }
    public void motion(float magnitude,float delta,long now) {
        if(delta>=2.4f) movingUntil=now+c.motionSeconds*1000L;
        if(c.mode==SHAKE && magnitude>=c.shakeSensitivity && now-lastShake>=1500) {
            motionToggled=!motionToggled;lastShake=now;
        }
    }
    public boolean isDark(){return dark;}
    public boolean hasLight(){return !Float.isNaN(lux);}
    public boolean moving(long now){return movingUntil>now;}
    public long elapsed(long now){return Math.max(0, now-started);}
    public boolean expired(long now){return c.timerSeconds>0 && elapsed(now)>=c.timerSeconds*1000L;}
    public long remaining(long now){return c.timerSeconds<=0?-1:Math.max(0,c.timerSeconds-(elapsed(now)/1000));}
    public static boolean sosOn(long elapsedMs) {
        // International distress pattern: three short, three long, three short.
        // 500ms unit keeps flash transitions slow; pause before repeating.
        int[] units={1,1,1,1,1,3,3,1,3,1,3,3,1,1,1,1,1,7};
        int total=0;for(int n:units)total+=n;
        long p=(Math.max(0,elapsedMs)/500)%total;
        for(int i=0;i<units.length;i++){if(p<units[i])return i%2==0;p-=units[i];}
        return false;
    }
    public boolean desired(long now,int minute,int battery) {
        if(expired(now) || battery<c.minimumBattery)return false;
        advanceLight(now);
        switch(c.mode) {
            case MANUAL: case COUNTDOWN: return true;
            case DARK: return dark;
            case SCHEDULE: return inWindow(minute,c.start,c.end);
            case BLINK: {
                long cycle=(Math.max(1,c.onSeconds)+(long)Math.max(1,c.offSeconds))*1000;
                return elapsed(now)%cycle<Math.max(1,c.onSeconds)*1000L;
            }
            case SOS: return sosOn(elapsed(now));
            case SHAKE: return motionToggled;
            case MOTION: return moving(now);
            case COMBINED: return dark && inWindow(minute,c.start,c.end);
            case RULES:
                boolean on=false;
                for(Rule r:c.rules) if(r.matches(minute,dark,moving(now),battery)){
                    if(!r.on)return false; // Explicit OFF rules have priority.
                    on=true;
                }
                return on;
            default:return false;
        }
    }
    public static String time(int minutes) {
        return String.format(java.util.Locale.US,"%02d:%02d",minutes/60,minutes%60);
    }
}
