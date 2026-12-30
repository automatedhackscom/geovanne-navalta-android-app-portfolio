package com.geo.geoflow;

import org.junit.Test;
import static org.junit.Assert.*;

public class SocialPlanTest {
    @Test public void correctTargets(){
        assertEquals("reels",new SocialPlan(SocialPlan.FACEBOOK,10,12,0,5).tab());
        assertEquals("reels",new SocialPlan(SocialPlan.LITE,10,12,0,5).tab());
        assertEquals("shorts",new SocialPlan(SocialPlan.YOUTUBE,10,12,0,5).tab());
    }
    private void reject(String pkg,int count,int play,int pause,int resume){
        try{new SocialPlan(pkg,count,play,pause,resume);fail("Expected invalid plan");}
        catch(IllegalArgumentException expected){}
    }
    @Test public void rejectsInvalidPackageAndLimits(){
        reject(SocialPlan.MESSENGER,1,10,0,5);
        reject(null,1,10,0,5);
        reject(SocialPlan.YOUTUBE,0,10,0,5);
        reject(SocialPlan.YOUTUBE,101,10,0,5);
        reject(SocialPlan.YOUTUBE,1,2,0,5);
        reject(SocialPlan.YOUTUBE,1,181,0,5);
        reject(SocialPlan.YOUTUBE,1,10,-1,5);
        reject(SocialPlan.YOUTUBE,1,10,121,5);
        reject(SocialPlan.YOUTUBE,1,10,5,0);
        reject(SocialPlan.YOUTUBE,1,10,5,61);
    }
    @Test public void respectsSessionBudget(){
        reject(SocialPlan.YOUTUBE,100,180,0,5);
        reject(SocialPlan.YOUTUBE,100,12,5,5);
        assertEquals(100,new SocialPlan(SocialPlan.YOUTUBE,100,15,0,5).videos);
        assertEquals(1,new SocialPlan(SocialPlan.FACEBOOK,1,180,120,60).videos);
    }
    @Test public void pauseOffDoesNotChargeResume(){
        assertEquals(100,new SocialPlan(SocialPlan.FACEBOOK,100,15,0,60).videos);
    }
    @Test public void exactNavigation(){
        assertTrue(SocialPlan.navigation("  Shorts, tab 2 of 5 ","shorts"));
        assertTrue(SocialPlan.navigation("REELS","reels"));
        assertFalse(SocialPlan.navigation("Create a reel","reels"));
        assertFalse(SocialPlan.navigation("Shorts settings","shorts"));
        assertFalse(SocialPlan.navigation(null,"shorts"));
    }
    @Test public void strictPlaybackLabels(){
        assertTrue(SocialPlan.playback("Pause video",true));
        assertTrue(SocialPlan.playback(" RESUME   VIDEO ",false));
        assertFalse(SocialPlan.playback("Play store",false));
        assertFalse(SocialPlan.playback("Play",true));
        assertFalse(SocialPlan.playback("Pause all notifications",true));
    }
}
