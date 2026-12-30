package com.geo.geoflow;

import org.junit.Test;
import static com.geo.geoflow.Routine.*;
import static org.junit.Assert.*;

public class RoutineTest {
    @Test public void practiceStartsWithPrivateTarget(){
        Routine r=demo();
        assertNull(r.error());
        assertEquals(PRACTICE,r.steps.get(0).pkg);
        assertEquals(Kind.TAP,r.steps.get(1).kind);
        assertEquals(Kind.SWIPE,r.steps.get(2).kind);
        assertEquals(5000,r.steps.get(1).x);
    }
    @Test public void bothFeedSamplesOnlyOpenThenSwipeUp(){
        for(boolean lite:new boolean[]{false,true}){
            Routine r=facebook(lite);
            assertNull(r.error());
            assertEquals(lite?LITE:FACEBOOK,r.steps.get(0).pkg);
            assertEquals(4000,r.steps.get(0).delay);
            assertEquals(3,r.steps.size());
            for(int i=1;i<3;i++){
                Step s=r.steps.get(i);assertEquals(Kind.SWIPE,s.kind);assertTrue(s.y>s.endY);
            }
        }
    }
    @Test public void noUntargetedGestures(){
        Routine r=new Routine("Empty");
        assertNotNull(r.error());
        r.steps.add(new Step(Kind.TAP));assertNotNull(r.error());
        r.steps.add(0,Step.open("","","No package"));assertNotNull(r.error());
    }
    @Test public void copyIsIndependent(){
        Routine r=demo(),clone=r.copy(true),snapshot=r.copy(false);
        assertNotEquals(r.id,clone.id);assertEquals(r.id,snapshot.id);
        clone.steps.get(1).x=219;snapshot.steps.clear();
        assertEquals(5000,r.steps.get(1).x);assertEquals(3,r.steps.size());
    }
    @Test public void newOpenChangesPickerTarget(){
        Routine r=demo();r.steps.add(Step.open(FACEBOOK,"","Facebook"));
        assertNull(r.targetBefore(0));
        assertEquals(PRACTICE,r.targetBefore(3).pkg);
        assertEquals(FACEBOOK,r.targetBefore(4).pkg);
    }
    @Test public void percentageEdgesAndRoundTrip(){
        for(int size:new int[]{1,320,720,1080,1920,2412,3840}){
            assertEquals(0,pixels(0,size));assertEquals(size-1,pixels(10000,size));
            for(int px=0;px<size;px++)assertEquals(px,pixels(units(px,size),size));
        }
        assertEquals(0,units(-20,1920));assertEquals(10000,units(3000,1920));
    }
    @Test public void malformedSwipeRejected(){
        Step s=new Step(Kind.SWIPE);s.endY=s.y;assertNotNull(s.error());
        s.endY=10001;assertNotNull(s.error());
        s.endY=2;s.duration=39;assertNotNull(s.error());
        s.duration=3000;s.delay=60000;assertNull(s.error());
        s.delay=60001;assertNotNull(s.error());
    }
    @Test public void waitAndRepeatLimits(){
        Routine r=demo();Step wait=new Step(Kind.WAIT);r.steps.add(wait);
        wait.duration=99;assertNotNull(r.error());wait.duration=60000;assertNull(r.error());
        r.rounds=MAX_ROUNDS;assertNull(r.error());r.rounds++;assertNotNull(r.error());
        r.rounds=1;r.startSeconds=0;assertNotNull(r.error());
        r.startSeconds=1;while(r.steps.size()<MAX_STEPS)r.steps.add(wait.copy());
        assertNull(r.error());r.steps.add(wait.copy());assertNotNull(r.error());
    }
    @Test public void readableTimesAndPositions(){
        assertEquals("1.5 s",time(1500));assertEquals("40 ms",time(40));assertEquals("2 s",time(2000));
        assertEquals("12.34% / 50%",point(1234,5000));
    }
}
