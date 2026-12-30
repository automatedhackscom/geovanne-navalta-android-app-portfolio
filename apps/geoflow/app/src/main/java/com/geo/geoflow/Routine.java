package com.geo.geoflow;

import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;

final class Routine {
    static final String PRACTICE = "@practice";
    static final String FACEBOOK = "com.facebook.katana";
    static final String LITE = "com.facebook.lite";
    static final int MAX_STEPS = 100, MAX_ROUNDS = 20, MAX_REPEATS = 30, MAX_TEXT = 300;
    static final long MAX_TIME = 3600000L;
    enum Kind { OPEN, TAP, SWIPE, WAIT, BACK, PAUSE, TEXT }

    static final class Step {
        final Kind kind;
        String pkg = "", activity = "", label = "", text = "";
        int x = 5000, y = 5000, endX = 5000, endY = 2500;
        int duration, delay, repeats = 1, interval = 180;

        Step(Kind kind) {
            this.kind = kind;
            duration = kind == Kind.WAIT ? 1500 : kind == Kind.SWIPE ? 500 : 85;
            delay = kind == Kind.OPEN ? 2200 : kind == Kind.WAIT || kind == Kind.PAUSE ? 0 : 750;
            if (kind == Kind.SWIPE) y = 7600;
        }
        static Step open(String pkg, String activity, String label) {
            Step s = new Step(Kind.OPEN);
            s.pkg = pkg; s.activity = activity; s.label = label;
            return s;
        }
        static Step doubleTap() {
            Step s = new Step(Kind.TAP);
            s.duration = 65; s.repeats = 2; s.interval = 95;
            return s;
        }
        static Step recorded(int x, int y, int x2, int y2, int ms, boolean drag) {
            Step s = new Step(drag ? Kind.SWIPE : Kind.TAP);
            s.x=x; s.y=y; s.endX=x2; s.endY=y2;
            s.duration = Math.max(40,Math.min(3000,ms));
            return s;
        }
        Step copy() {
            Step s = new Step(kind);
            s.pkg = pkg; s.activity = activity; s.label = label; s.text = text;
            s.x = x; s.y = y; s.endX = endX; s.endY = endY;
            s.duration = duration; s.delay = delay; s.repeats = repeats; s.interval = interval;
            return s;
        }
        boolean gesture() { return kind == Kind.TAP || kind == Kind.SWIPE; }
        String title() {
            switch (kind) {
                case OPEN: return "Buksan ang " + label;
                case TAP:
                    if (duration<200 && repeats==2 && interval<=200) return "Double tap";
                    return (duration>=500 ? "Long press" : "Tap") + (repeats>1 ? " × "+repeats : "");
                case SWIPE: return repeats>1 ? "Swipe × "+repeats : "Swipe";
                case WAIT: return "Maghintay";
                case PAUSE: return "Hintayin ang Resume";
                case TEXT: return "Ilagay ang teksto";
                default: return "Back";
            }
        }
        String description() {
            String gap = "   ·   +" + time(delay);
            String rhythm = repeats>1 ? "\nPagitan ng ulit  " + time(interval) : "";
            switch (kind) {
                case OPEN: return (PRACTICE.equals(pkg) ? "Practice screen" : pkg) + gap;
                case TAP: return point(x, y) + "   ·   " + time(duration) + gap + rhythm;
                case SWIPE: return point(x,y) + " → " + point(endX,endY) + "\n" + time(duration) + gap + rhythm;
                case WAIT: return time(duration);
                case PAUSE: return "Ihanda ang screen at pindutin ang Resume.";
                case TEXT: return text.length() + " character sa aktibong field" + gap;
                default: return "Bumalik sa nakaraang screen" + gap;
            }
        }
        long estimate() {
            if (kind==Kind.WAIT) return duration;
            if (kind==Kind.PAUSE) return 0;
            return delay + (gesture() ? (long)duration*repeats+(long)interval*(repeats-1) : 0);
        }
        String error() {
            if (delay < 0 || delay > 60000) return "Gamitin ang 0–60000 ms para sa pagitan.";
            if (kind == Kind.OPEN && (pkg.trim().isEmpty() || label.trim().isEmpty())) return "Pumili ng app.";
            if (kind == Kind.WAIT && (duration < 100 || duration > 60000)) return "Maghintay nang 100–60000 ms.";
            if (kind == Kind.TEXT && (text.trim().isEmpty() || text.length()>MAX_TEXT || !clean(text)))
                return "Maglagay ng 1–300 character sa isang linya.";
            if (repeats < 1 || repeats > MAX_REPEATS || !gesture() && repeats != 1)
                return "Pumili ng 1–30 ulit para sa gesture.";
            if (gesture()) {
                if (interval < 60 || interval > 60000) return "Itakda ang pagitan ng ulit sa 60–60000 ms.";
                if (duration < 40 || duration > 3000) return "Itakda ang tagal sa 40–3000 ms.";
                if (!valid(x) || !valid(y) || (kind == Kind.SWIPE && (!valid(endX) || !valid(endY))))
                    return "Gamitin ang 0–100% para sa mga coordinate.";
                if (kind == Kind.SWIPE && x == endX && y == endY) return "Pumili ng magkaibang simula at dulo.";
            }
            return null;
        }
        private static boolean valid(int n) { return n >= 0 && n <= 10000; }
    }

    String id = UUID.randomUUID().toString(), name;
    int rounds = 1, startSeconds = 3, roundGap;
    boolean pinned;
    final ArrayList<Step> steps = new ArrayList<>();
    Routine(String name) { this.name = name; }

    Routine copy(boolean asNew) {
        Routine r = new Routine(asNew ? shortName(name," (kopya)") : name);
        if (!asNew) r.id = id;
        r.rounds = rounds; r.startSeconds = startSeconds; r.roundGap = roundGap; r.pinned=pinned;
        for (Step s : steps) r.steps.add(s.copy());
        return r;
    }
    static boolean clean(String s) {
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(Character.isISOControl(c) || (c>=0x2028 && c<=0x202e) || (c>=0x2066 && c<=0x2069))return false;
            if(Character.isHighSurrogate(c)){
                if(++i>=s.length() || !Character.isLowSurrogate(s.charAt(i)))return false;
            }else if(Character.isLowSurrogate(c))return false;
        }
        return true;
    }
    static String shortName(String name,String suffix){
        int count=Math.min(60-suffix.length(),name.length());
        if(count>0 && Character.isHighSurrogate(name.charAt(count-1)))count--;
        return name.substring(0,count)+suffix;
    }
    static Routine demo() {
        Routine r = new Routine("Subukan ang mga gesture");
        r.steps.add(Step.open(PRACTICE,"","Practice"));
        r.steps.add(new Step(Kind.TAP));
        Step swipe=new Step(Kind.SWIPE);
        swipe.endY=3500;
        r.steps.add(swipe);
        return r;
    }
    static Routine facebook(boolean lite) {
        Routine r = new Routine(lite ? "Facebook Lite · Feed" : "Facebook · Feed");
        Step launch = Step.open(lite ? LITE : FACEBOOK,"",lite ? "Facebook Lite" : "Facebook");
        launch.delay = 4000;
        r.steps.add(launch);
        Step swipe = new Step(Kind.SWIPE);
        swipe.x = swipe.endX = 4800;
        swipe.delay = 1800;
        r.steps.add(swipe);
        r.steps.add(swipe.copy());
        return r;
    }
    static Routine rehearsal(){
        Routine r = new Routine("Double tap at paghinto");
        r.steps.add(Step.open(PRACTICE,"","Practice"));
        r.steps.add(Step.doubleTap());
        r.steps.add(new Step(Kind.PAUSE));
        Step s = new Step(Kind.SWIPE);
        s.repeats=2; s.interval=900; s.endY=3800;
        r.steps.add(s);
        return r;
    }
    static Routine textDemo(){
        Routine r=new Routine("Pagsasanay sa teksto");
        r.steps.add(Step.open(PRACTICE,"","Practice"));
        r.steps.add(new Step(Kind.PAUSE));
        Step s=new Step(Kind.TEXT);
        s.text="Kumusta, GeoFlow!";
        r.steps.add(s);
        return r;
    }
    Step targetBefore(int index) {
        for (int i = Math.min(steps.size(),index)-1; i >= 0; i--)
            if (steps.get(i).kind == Kind.OPEN) return steps.get(i);
        return null;
    }
    long estimate() {
        long oneRound=0;
        for(Step s:steps)oneRound+=s.estimate();
        return startSeconds*1000L + oneRound*rounds + (long)roundGap*(rounds-1);
    }
    String error() {
        if (steps.isEmpty() || steps.get(0).kind != Kind.OPEN) return "Unahin ang pagbukas ng app.";
        if (steps.size() > MAX_STEPS || rounds < 1 || rounds > MAX_ROUNDS ||
                startSeconds < 1 || startSeconds > 30 || roundGap<0 || roundGap>60000)
            return "Suriin ang bilang ng hakbang, ulit at countdown.";
        for (int i = 0; i < steps.size(); i++) {
            String err = steps.get(i).error();
            if (err != null) return "Hakbang " + (i+1) + " · " + err;
        }
        return null;
    }
    String runError(){
        String err=error();
        if(err!=null)return err;
        return estimate()>=MAX_TIME ? "Lampas sa oras ang plano. Bawasan ang ulit o mga pahinga para magkasya sa isang oras." : null;
    }
    static String number(int n) {
        if (n % 100 == 0) return String.valueOf(n / 100);
        return String.format(Locale.US, "%.2f", n / 100.0).replaceFirst("0$", "");
    }
    static String point(int x, int y) { return number(x) + "% / " + number(y) + "%"; }
    static String time(int ms) {
        return ms < 1000 ? ms + " ms" : (ms % 1000 == 0 ? "" + ms / 1000 :
                String.format(Locale.US, "%.3f", ms / 1000.0).replaceFirst("0+$", "")) + " s";
    }
    static String clock(long ms) {
        long s=(ms+999)/1000;
        return String.format(Locale.US,"%d:%02d",s/60,s%60);
    }
    static int pixels(int units, int extent) {
        return (int)Math.round(units * Math.max(0, extent-1) / 10000.0);
    }
    static int units(float px, int extent) {
        return Math.max(0,Math.min(10000,Math.round(px * 10000f / Math.max(1, extent-1))));
    }
}
