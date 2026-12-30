package com.geo.geoflow;

import org.junit.Test;
import static com.geo.geoflow.Routine.*;
import static org.junit.Assert.*;

public class PlaybackTest {
    @Test public void doubleTapGapIsNotAddedAfterSecondTap(){
        Routine r=rehearsal();
        RunCursor c=new RunCursor(r);
        assertEquals(2200,c.advance());
        assertEquals(Kind.TAP,c.step().kind);
        assertEquals(95,c.advance());assertEquals(1,c.index);assertEquals(1,c.repeat);
        assertEquals(750,c.advance());assertEquals(0,c.repeat);
        assertEquals(Kind.PAUSE,c.step().kind);assertEquals(0,c.advance());
        assertEquals(900,c.advance());assertFalse(c.done);
        assertEquals(750,c.advance());assertTrue(c.done);
    }
    @Test public void roundGapOnlyBetweenRounds(){
        Routine r=new Routine("One");r.rounds=3;r.roundGap=500;
        r.steps.add(Step.open(PRACTICE,"","Practice"));
        RunCursor c=new RunCursor(r);
        assertEquals(2700,c.advance());assertEquals(1,c.round);
        assertEquals(2700,c.advance());assertEquals(2,c.round);
        assertEquals(2200,c.advance());assertTrue(c.done);
        assertEquals(10600L,r.estimate());
    }
    @Test public void estimateAgreesWithEveryExecutedAction(){
        for(int times=1;times<=MAX_REPEATS;times++){
            Routine r=rehearsal();r.steps.add(new Step(Kind.WAIT));r.steps.add(new Step(Kind.BACK));
            r.steps.get(3).repeats=times;r.rounds=MAX_ROUNDS;r.roundGap=432;
            long total=r.startSeconds*1000L;int calls=0;RunCursor c=new RunCursor(r);
            while(!c.done){
                Step s=c.step();
                if(s.kind==Kind.WAIT || s.gesture())total+=s.duration;
                total+=c.advance();assertTrue(++calls<1000);
            }
            assertEquals((6+times)*r.rounds,calls);assertEquals(r.estimate(),total);
        }
    }
    @Test public void invalidTimingRejected(){
        Routine r=rehearsal();Step s=r.steps.get(1);
        s.repeats=0;assertNotNull(r.error());s.repeats=31;assertNotNull(r.error());
        s.repeats=30;s.interval=59;assertNotNull(r.error());s.interval=60001;assertNotNull(r.error());
        s.interval=60000;assertNull(r.error());r.roundGap=60001;assertNotNull(r.error());
        r.roundGap=0;r.steps.get(2).repeats=2;assertNotNull(r.error());
    }
    @Test public void longPlanIsEditableButCannotRun(){
        Routine r=demo();r.rounds=20;
        while(r.steps.size()<MAX_STEPS){
            Step s=new Step(Kind.TAP);s.repeats=30;s.interval=60000;r.steps.add(s);
        }
        assertNull(r.error());assertTrue(r.estimate()>Integer.MAX_VALUE);assertNotNull(r.runError());
    }
    @Test public void markDurationsAndGestureTypes(){
        Step t=Step.recorded(5555,3333,5555,3333,11,false);
        assertEquals(40,t.duration);assertEquals(Kind.TAP,t.kind);
        Step d=Step.recorded(300,333,300,222,4000,true);
        assertEquals(3000,d.duration);assertEquals(Kind.SWIPE,d.kind);assertNull(d.error());
        assertNotNull(Step.recorded(55,55,55,55,500,true).error());
    }
    @Test public void textSampleWaitsForUserAndStaysInPractice(){
        Routine r=textDemo();assertNull(r.runError());assertEquals(3,r.steps.size());
        assertEquals(PRACTICE,r.targetBefore(2).pkg);
        assertEquals(Kind.PAUSE,r.steps.get(1).kind);
        assertEquals(Kind.TEXT,r.steps.get(2).kind);
    }
    @Test public void fieldTextAndCopies(){
        Step t=new Step(Kind.TEXT);
        assertNotNull(t.error());t.text="Hi\nthere";assertNotNull(t.error());
        t.text="Kumusta, Geo!";assertNull(t.error());
        Routine r=rehearsal();r.steps.add(t);r.pinned=true;r.roundGap=1000;
        Routine copy=r.copy(true);t.text="new";assertEquals("Kumusta, Geo!",copy.steps.get(4).text);
        assertTrue(copy.pinned);assertEquals(1000,copy.roundGap);
        assertEquals(2,copy.steps.get(1).repeats);assertEquals(95,copy.steps.get(1).interval);
        assertFalse(copy.steps.get(4).description().contains("Kumusta"));
        StringBuilder longText=new StringBuilder();
        for(int i=0;i<301;i++)longText.append('x');
        t.text=longText.toString();assertNotNull(t.error());
    }
    @Test public void undoRedoAndBranch(){
        Routine r=demo();EditHistory h=new EditHistory();
        h.remember(r);r.steps.remove(1);h.remember(r);r.pinned=true;
        r=h.change(r,true);assertFalse(r.pinned);assertEquals(2,r.steps.size());
        r=h.change(r,true);assertEquals(3,r.steps.size());assertFalse(h.canUndo());
        r=h.change(r,false);assertEquals(2,r.steps.size());assertTrue(h.canRedo());
        h.remember(r);r.name="Test";assertFalse(h.canRedo());
        r=h.change(r,true);assertNotEquals("Test",r.name);
        h.clear();assertFalse(h.canUndo());assertFalse(h.canRedo());
    }
    @Test public void historyIsBoundedAndIsolated(){
        Routine r=demo();EditHistory h=new EditHistory();
        for(int i=0;i<40;i++){h.remember(r);r.name="Item "+i;}
        Routine other=demo();assertSame(other,h.change(other,true));
        int count=0;while(h.canUndo()){r=h.change(r,true);count++;}
        assertEquals(25,count);assertEquals("Item 14",r.name);
    }
    @Test public void unicodeAndFormatting(){
        assertTrue(clean("Kumusta 👋"));assertFalse(clean("Test\u202e"));
        StringBuilder original=new StringBuilder();for(int i=0;i<51;i++)original.append('a');
        String copy=shortName(original+"👋", " (kopya)");
        assertTrue(clean(copy));assertTrue(copy.length()<=60);
        assertEquals("1:00",clock(60000));assertEquals("1:01",clock(60001));assertEquals("0:00",clock(0));
    }
}
