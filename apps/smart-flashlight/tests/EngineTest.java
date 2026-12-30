import com.geo.smartflashlight.Engine;

/** Dependency-free regression tests; compile this with Engine.java using JDK 17+. */
public class EngineTest {
    static int passed=0;
    static void check(String description,boolean condition){
        if(!condition)throw new AssertionError(description);
        passed++;System.out.println("PASS "+description);
    }
    public static void main(String[] args){
        check("daytime window starts inclusive",Engine.inWindow(480,480,1020));
        check("daytime window ends exclusive",!Engine.inWindow(1020,480,1020));
        check("overnight 23:00",Engine.inWindow(1380,1080,360));
        check("overnight 02:00",Engine.inWindow(120,1080,360));
        check("overnight midday excluded",!Engine.inWindow(720,1080,360));
        check("equal times disabled",!Engine.inWindow(600,600,600));
        Engine.Config c=new Engine.Config();c.mode=Engine.DARK;
        Engine e=new Engine(c,0);
        check("unknown sensor remains off",!e.desired(0,720,80));
        e.light(5,100);
        check("dark debounce before 3s",!e.desired(3099,720,80));
        check("dark stable 3 seconds",e.desired(3100,720,80));
        e.light(30,4000);check("hysteresis middle retains on",e.desired(5000,720,80));
        e.light(90,5100);check("minimum on dwell suppresses flicker",e.desired(10000,720,80));
        check("bright debounce begins after dwell",e.desired(11100,720,80));
        check("bright stable off",!e.desired(16100,720,80));
        c.mode=Engine.COUNTDOWN;c.timerSeconds=60;e=new Engine(c,123);
        check("timer active 59 seconds",e.desired(60122,0,100));
        check("timer expiry exact",e.expired(60123)&&!e.desired(60123,0,100));
        c.timerSeconds=0;c.mode=Engine.BLINK;c.onSeconds=2;c.offSeconds=3;e=new Engine(c,0);
        check("blink on phase",e.desired(1999,0,100));
        check("blink off phase",!e.desired(2000,0,100));
        check("blink repeats",e.desired(5000,0,100));
        check("low battery overrides modes",!e.desired(5000,0,14));
        check("SOS first dot",Engine.sosOn(0));
        check("SOS first gap",!Engine.sosOn(500));
        check("SOS second dot",Engine.sosOn(1000));
        c.mode=Engine.SHAKE;e=new Engine(c,0);
        check("shake begins off",!e.desired(0,0,100));
        e.motion(25,5,0);check("shake turns on",e.desired(10,0,100));
        e.motion(25,5,100);check("shake cooldown",e.desired(110,0,100));
        e.motion(25,5,1600);check("second shake turns off",!e.desired(1610,0,100));
        c.mode=Engine.MOTION;c.motionSeconds=20;e=new Engine(c,0);
        e.motion(10,3,100);check("motion holds",e.desired(20099,0,100));
        check("motion expires",!e.desired(20100,0,100));
        c.mode=Engine.COMBINED;e=new Engine(c,0);e.light(1,0);
        check("combined dark outside schedule",!e.desired(3000,720,100));
        check("combined dark inside schedule",e.desired(3001,120,100));
        c.mode=Engine.RULES;Engine.Rule on=new Engine.Rule();on.time=true;on.start=1080;on.end=360;
        c.rules.add(on);e=new Engine(c,0);
        check("custom rule matches overnight",e.desired(0,120,80));
        check("custom rule misses daytime",!e.desired(0,720,80));
        Engine.Rule off=new Engine.Rule();off.on=false;off.minBattery=80;c.rules.add(off);
        check("OFF rule overrides matching ON",!e.desired(0,120,90));
        check("nonmatching OFF rule does not override",e.desired(0,120,70));
        check("rule serialization round-trip",on.encode().equals(Engine.Rule.decode(on.encode()).encode()));
        System.out.println("ALL "+passed+" assertions passed.");
    }
}
