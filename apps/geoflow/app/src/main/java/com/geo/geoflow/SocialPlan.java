package com.geo.geoflow;

import java.util.Locale;

/** Immutable, validated configuration. Times are seconds; no unattended infinite loop. */
final class SocialPlan {
    static final String FACEBOOK="com.facebook.katana", LITE="com.facebook.lite",
            YOUTUBE="com.google.android.youtube", MESSENGER="com.facebook.orca";
    static final int MAX_SESSION_SECONDS=1800;
    final String pkg;
    final int videos, playSeconds, pauseSeconds, resumeSeconds;
    SocialPlan(String pkg,int videos,int playSeconds,int pauseSeconds,int resumeSeconds){
        if(!FACEBOOK.equals(pkg) && !LITE.equals(pkg) && !YOUTUBE.equals(pkg))
            throw new IllegalArgumentException("Hindi suportadong video app.");
        if(videos<1 || videos>100 || playSeconds<3 || playSeconds>180 || pauseSeconds<0 || pauseSeconds>120 || resumeSeconds<1 || resumeSeconds>60)
            throw new IllegalArgumentException("1–100 videos, 3–180 s play, 0–120 s pause, 1–60 s resume.");
        if((long)videos*(playSeconds+pauseSeconds+(pauseSeconds>0?resumeSeconds:0)+2)>MAX_SESSION_SECONDS-60)
            throw new IllegalArgumentException("Bawasan ang videos o oras. Maximum 30 minuto kasama ang navigation.");
        this.pkg=pkg;this.videos=videos;this.playSeconds=playSeconds;this.pauseSeconds=pauseSeconds;this.resumeSeconds=resumeSeconds;
    }
    String name(){return YOUTUBE.equals(pkg)?"YouTube Shorts":LITE.equals(pkg)?"Facebook Lite Reels":"Facebook Reels";}
    String tab(){return YOUTUBE.equals(pkg)?"shorts":"reels";}
    static String normal(CharSequence s){
        return s==null?"":s.toString().trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
    }
    static boolean exact(CharSequence s,String... choices){
        String n=normal(s);
        for(String c:choices)if(n.equals(c))return true;
        return false;
    }
    static boolean navigation(CharSequence s,String tab){
        String n=normal(s);
        return exact(n,tab,tab+", tab",tab+" tab",tab+", button",tab+" button",tab+", selected",tab+", selected, tab") ||
                n.startsWith(tab+", tab ") || n.startsWith(tab+" tab ");
    }
    static boolean playback(CharSequence s,boolean pause){
        return pause?exact(s,"pause","pause video","pause playback","pause shorts","pause reel","i-pause"):
                exact(s,"play","play video","playback resume","resume video","resume playback","i-play");
    }
}
