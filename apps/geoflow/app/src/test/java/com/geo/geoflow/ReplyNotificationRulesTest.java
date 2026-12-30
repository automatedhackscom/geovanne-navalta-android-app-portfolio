package com.geo.geoflow;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReplyNotificationRulesTest {
    @Test public void groupMetadataOptionalForMatchingSenderAndTitle(){
        assertTrue(ReplyNotificationRules.likelyOneToOne(null,null,"Juan","Juan"));
        assertTrue(ReplyNotificationRules.likelyOneToOne(null,"Juan"," JUAN ","Juan"));
        assertFalse(ReplyNotificationRules.likelyOneToOne(null,"Family","Juan","Juan"));
        assertFalse(ReplyNotificationRules.likelyOneToOne(null,null,"Family","Juan"));
        assertFalse(ReplyNotificationRules.likelyOneToOne(true,null,"Juan","Juan"));
        assertTrue(ReplyNotificationRules.likelyOneToOne(false,null,"Alias","Juan"));
    }
    @Test public void identityPrefersStableIdsOverDisplayName(){
        assertFalse(ReplyNotificationRules.sameIdentity("sender","me",null,null,"Geo","Geo"));
        assertTrue(ReplyNotificationRules.sameIdentity("same","same",null,null,"New Name","Old Name"));
        assertTrue(ReplyNotificationRules.sameIdentity(null,null,"uri","uri","A","B"));
        assertTrue(ReplyNotificationRules.sameIdentity(null,null,null,null,"Geo"," Geo "));
        assertFalse(ReplyNotificationRules.sameIdentity(null,null,null,null,"Juan","Geo"));
    }
    @Test public void localizedUntypedReplyButNotAnUnownedOrNonTextAction(){
        assertTrue(ReplyNotificationRules.eligibleAction(true,true,false,false,0));
        assertTrue(ReplyNotificationRules.eligibleAction(true,true,true,false,1));
        assertFalse(ReplyNotificationRules.eligibleAction(false,true,true,true,1));
        assertFalse(ReplyNotificationRules.eligibleAction(true,false,true,true,1));
        assertFalse(ReplyNotificationRules.eligibleAction(true,true,false,false,2));
    }
    @Test public void stableTimeAndFreshness(){
        assertEquals(10L,ReplyNotificationRules.messageTime(10,11));
        assertEquals(11L,ReplyNotificationRules.messageTime(0,11));
        assertFalse(ReplyNotificationRules.fresh(0,100));
        assertFalse(ReplyNotificationRules.fresh(101,100));
        assertTrue(ReplyNotificationRules.fresh(1,1+ReplyPolicy.FRESH));
        assertFalse(ReplyNotificationRules.fresh(1,2+ReplyPolicy.FRESH));
    }
}
