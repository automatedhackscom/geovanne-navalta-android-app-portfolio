package com.geo.geoflow;

/** Explicit opt-in session timing based on monotonic time; 0 duration = until turned off. */
final class ReplySchedule {
    private boolean active;
    private long end;
    private int cooldownMinutes;
    void start(int durationMinutes,int intervalMinutes,long now){
        if(durationMinutes<0||intervalMinutes<1||now<0||now>Long.MAX_VALUE-durationMinutes*60_000L)
            throw new IllegalArgumentException("Maglagay ng valid na session at cooldown (minimum 1 minuto).");
        active=true;cooldownMinutes=intervalMinutes;
        end=durationMinutes==0?0:now+durationMinutes*60_000L;
    }
    void stop(){active=false;end=0;}
    boolean active(long now){return active&&(end==0||now<end);}
    boolean unlimited(){return active&&end==0;}
    long remainingMinutes(long now){return end==0?0:Math.max(0,(end-now+59_999L)/60_000L);}
    int intervalMinutes(){return cooldownMinutes;}
    long cooldownMillis(){return cooldownMinutes*60_000L;}
}
