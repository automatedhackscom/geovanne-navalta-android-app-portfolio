package com.geo.camerarecorder;

public final class ZoomMath {
    private ZoomMath() {}
    public static float value(long elapsedMs, long intervalMs, float max) {
        if (intervalMs <= 0 || max <= 1f) return 1f;
        double phase = (Math.max(0L, elapsedMs) % (2.0 * intervalMs)) / intervalMs;
        double t = phase <= 1 ? phase : 2 - phase;
        double eased = (1 - Math.cos(Math.PI * t)) / 2;
        return (float)(1 + (max - 1) * eased);
    }
    public static float pattern(long elapsed,long interval,float min,float max,int pattern,long hold){
        if(interval<=0||max<=min)return min;hold=Math.max(0,hold);double p=Math.max(0,elapsed)%(2.0*(interval+hold));double t=p<interval?p/interval:p<interval+hold?1:p<2.0*interval+hold?1-(p-interval-hold)/interval:0;
        double e=pattern==1?t:pattern==2?Math.min(1,t*1.5):pattern==3?(t<.5?2*t*t:1-2*(1-t)*(1-t)):(1-Math.cos(Math.PI*t))/2;return (float)(min+(max-min)*e);
    }
    /** User keyframes use normalized percentages of a complete cycle; endpoints must match. */
    public static float[][] parseKeyframes(String text){
        String[] tokens=text.trim().split(",");if(tokens.length<2||tokens.length>20)throw new IllegalArgumentException("Use 2–20 keyframes");float[][] keys=new float[tokens.length][2];float prev=-1;
        for(int i=0;i<tokens.length;i++){String[] pair=tokens[i].trim().split(":");if(pair.length!=2)throw new IllegalArgumentException("Use percent:zoom pairs");float t=Float.parseFloat(pair[0]),z=Float.parseFloat(pair[1]);if(!Float.isFinite(t)||!Float.isFinite(z)||t<0||t>100||t<=prev||z<1||z>10)throw new IllegalArgumentException("Percentages must increase; zoom 1–10");keys[i][0]=t;keys[i][1]=z;prev=t;}
        if(keys[0][0]!=0||keys[keys.length-1][0]!=100||keys[0][1]!=keys[keys.length-1][1])throw new IllegalArgumentException("Start at 0, end at 100, with matching zoom");return keys;
    }
    public static float keyframeValue(float[][] keys,long elapsed,long interval){if(interval<=0)return keys[0][1];float t=(float)((Math.max(0,elapsed)%(2.0*interval))*100/(2.0*interval));for(int i=1;i<keys.length;i++)if(t<=keys[i][0]){float u=(t-keys[i-1][0])/(keys[i][0]-keys[i-1][0]);return keys[i-1][1]+u*(keys[i][1]-keys[i-1][1]);}return keys[keys.length-1][1];}
    public static float clamp(float requested, float max) {
        if (!Float.isFinite(requested) || !Float.isFinite(max)) return 1f;
        return Math.max(1f, Math.min(requested, Math.max(1f, max)));
    }
}
