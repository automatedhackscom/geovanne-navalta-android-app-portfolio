package com.geo.geoflow;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReplyScheduleTest {
    @Test public void indefiniteUntilExplicitStop(){
        ReplySchedule session=new ReplySchedule();
        session.start(0,1,1000);
        assertTrue(session.active(1000));assertTrue(session.unlimited());
        assertTrue(session.active(10_000_000_000L));
        assertEquals(60_000L,session.cooldownMillis());
        session.stop();assertFalse(session.active(10_000_000_000L));assertFalse(session.unlimited());
    }
    @Test public void oneMinuteTimedSession(){
        ReplySchedule session=new ReplySchedule();session.start(1,1,1000);
        assertTrue(session.active(60_999));assertFalse(session.active(61_000));
        assertEquals(1L,session.remainingMinutes(1000));assertEquals(0L,session.remainingMinutes(61_000));
    }
    @Test public void noOldSixtyMinuteMaximum(){
        ReplySchedule session=new ReplySchedule();session.start(1440,120,100);
        assertTrue(session.active(61*60_000L));assertEquals(7_200_000L,session.cooldownMillis());
        assertFalse(session.active(100+1440*60_000L));assertFalse(session.unlimited());
    }
    @Test public void badScheduleRejected(){
        ReplySchedule s=new ReplySchedule();
        for(int[] args:new int[][]{{-1,1},{1,0},{0,-1}}){
            try{s.start(args[0],args[1],0);fail("Expected invalid schedule");}catch(IllegalArgumentException expected){}
        }
    }
}
