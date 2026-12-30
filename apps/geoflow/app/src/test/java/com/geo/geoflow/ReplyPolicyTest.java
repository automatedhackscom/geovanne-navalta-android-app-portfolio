package com.geo.geoflow;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReplyPolicyTest {
    @Test public void rejectMissingOrStaleMessage(){
        ReplyPolicy p=new ReplyPolicy();
        assertFalse(p.reserve(null,"a",0,0));
        assertFalse(p.reserve("t",null,0,0));
        assertFalse(p.reserve("t","a",-1,0));
        assertFalse(p.reserve("t","a",ReplyPolicy.FRESH+1,0));
        assertTrue(p.reserve("t","a",ReplyPolicy.FRESH,0));
    }
    @Test public void deduplicateEvenAfterCooldown(){
        ReplyPolicy p=new ReplyPolicy();
        assertTrue(p.reserve("t","a",0,0));
        assertFalse(p.reserve("t","a",0,ReplyPolicy.COOLDOWN));
        assertTrue(p.reserve("t","b",0,ReplyPolicy.COOLDOWN));
    }
    @Test public void rateLimitThread(){
        ReplyPolicy p=new ReplyPolicy();
        assertTrue(p.reserve("t","a",0,0));
        assertFalse(p.reserve("t","b",0,ReplyPolicy.COOLDOWN-1));
        assertTrue(p.reserve("t","b",0,ReplyPolicy.COOLDOWN));
    }
    @Test public void respectsGlobalQuota(){
        ReplyPolicy p=new ReplyPolicy();
        for(int i=0;i<ReplyPolicy.MAX_HOUR;i++)assertTrue(p.reserve("t"+i,"e"+i,0,i));
        assertFalse(p.reserve("new","new",0,ReplyPolicy.HOUR-1));
        assertTrue(p.reserve("new","new",0,ReplyPolicy.HOUR));
    }
    @Test public void templateLimits(){
        assertFalse(ReplyPolicy.validTemplate(null));
        assertFalse(ReplyPolicy.validTemplate("  "));
        assertTrue(ReplyPolicy.validTemplate("Salamat!"));
        assertTrue(ReplyPolicy.validTemplate("a".repeat(500)));
        assertFalse(ReplyPolicy.validTemplate("a".repeat(501)));
    }
    @Test public void autoOneMinuteAndNoRetryFromSkippedUpdate(){
        ReplyPolicy p=new ReplyPolicy();
        long gap=60_000;
        assertEquals(ReplyPolicy.Decision.ACCEPTED,p.reserveAuto("t","a",0,0,gap));
        assertEquals(ReplyPolicy.Decision.CONVERSATION_WAIT,p.reserveAuto("t","b",0,gap-1,gap));
        assertEquals(ReplyPolicy.Decision.DUPLICATE,p.reserveAuto("t","b",1,gap,gap));
        assertEquals(ReplyPolicy.Decision.ACCEPTED,p.reserveAuto("t","c",0,gap,gap));
        assertEquals(ReplyPolicy.Decision.ACCEPTED,p.reserveAuto("t","d",0,gap*2,gap));
    }
    @Test public void configurableCooldownAcrossHours(){
        ReplyPolicy p=new ReplyPolicy();long cooldown=120*60_000L;
        assertEquals(ReplyPolicy.Decision.ACCEPTED,p.reserveAuto("t","a",0,0,cooldown));
        assertEquals(ReplyPolicy.Decision.CONVERSATION_WAIT,p.reserveAuto("t","b",0,60*60_000L,cooldown));
        assertEquals(ReplyPolicy.Decision.ACCEPTED,p.reserveAuto("t","c",0,cooldown,cooldown));
    }
    @Test public void globalMinimumPreventsBurstsButAllowsEachMinute(){
        ReplyPolicy p=new ReplyPolicy();long gap=60_000;
        for(int i=0;i<70;i++){
            assertEquals(ReplyPolicy.Decision.ACCEPTED,p.reserveAuto("t"+i,"a"+i,0,i*gap,gap));
            assertEquals(ReplyPolicy.Decision.GLOBAL_WAIT,p.reserveAuto("other"+i,"b"+i,0,i*gap+1,gap));
        }
    }
    @Test public void manualAndAutoShareAttemptDedupe(){
        ReplyPolicy p=new ReplyPolicy();
        assertTrue(p.reserve("t","e",0,0));
        assertEquals(ReplyPolicy.Decision.DUPLICATE,p.reserveAuto("t","e",0,60_000,60_000));
        assertEquals(ReplyPolicy.Decision.ACCEPTED,p.reserveAuto("t","second",0,60_000,60_000));
        assertFalse(p.reserve("t","second",0,60_000));
    }
    @Test public void staleAndInvalidAuto(){
        ReplyPolicy p=new ReplyPolicy();
        assertEquals(ReplyPolicy.Decision.STALE,p.reserveAuto("t","e",ReplyPolicy.FRESH+1,0,60_000));
        assertEquals(ReplyPolicy.Decision.STALE,p.reserveAuto("t","e",0,0,59_999));
        assertEquals(ReplyPolicy.Decision.STALE,p.reserveAuto(null,"e",0,0,60_000));
    }
    @Test public void manualPruningDoesNotEraseLongCooldown(){
        ReplyPolicy p=new ReplyPolicy();
        assertEquals(ReplyPolicy.Decision.ACCEPTED,p.reserveAuto("t","a",0,0,7_200_000));
        assertTrue(p.reserve("another","manual",0,3_700_000));
        assertEquals(ReplyPolicy.Decision.CONVERSATION_WAIT,p.reserveAuto("t","b",0,3_800_000,7_200_000));
    }
    @Test public void rateLimitedEventNotRetriedAtFreshBoundary(){
        ReplyPolicy p=new ReplyPolicy();
        assertEquals(ReplyPolicy.Decision.ACCEPTED,p.reserveAuto("t","a",0,0,60_000));
        assertEquals(ReplyPolicy.Decision.GLOBAL_WAIT,p.reserveAuto("x","b",0,1,60_000));
        assertEquals(ReplyPolicy.Decision.DUPLICATE,p.reserveAuto("x","b",ReplyPolicy.FRESH,1+ReplyPolicy.FRESH,60_000));
    }
}
