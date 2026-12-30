package com.geo.geoflow;

/** Pure, testable notification compatibility checks. No incoming message body is retained. */
final class ReplyNotificationRules {
    private ReplyNotificationRules(){}
    static boolean nonblank(CharSequence v){return v!=null&&!v.toString().trim().isEmpty();}
    static boolean sameName(CharSequence a,CharSequence b){
        return nonblank(a)&&nonblank(b)&&SocialPlan.normal(a).equals(SocialPlan.normal(b));
    }
    static boolean sameIdentity(String fromKey,String meKey,String fromUri,String meUri,CharSequence from,CharSequence me){
        if(nonblank(fromKey)&&nonblank(meKey)&&fromKey.equals(meKey))return true;
        if(nonblank(fromUri)&&nonblank(meUri)&&fromUri.equals(meUri))return true;
        // Distinct IDs take precedence over identical display names.
        if(nonblank(fromKey)&&nonblank(meKey)||nonblank(fromUri)&&nonblank(meUri))return false;
        return sameName(from,me);
    }
    static boolean likelyOneToOne(Boolean group,CharSequence conversation,CharSequence title,CharSequence sender){
        if(Boolean.TRUE.equals(group))return false;
        if(Boolean.FALSE.equals(group))return true;
        return nonblank(sender)&&sameName(title,sender)&&
                (!nonblank(conversation)||sameName(conversation,sender));
    }
    static boolean fresh(long time,long now){return time>0&&time<=now&&now-time<=ReplyPolicy.FRESH;}
    static long messageTime(long timestamp,long posted){return timestamp>0?timestamp:posted;}
    static boolean eligibleAction(boolean owned,boolean freeForm,boolean replySemantic,boolean namedReply,int semantic){
        // Only allow unlabeled/unclassified actions if they are free-form and SEMANTIC_ACTION_NONE.
        return owned&&freeForm&&(replySemantic||namedReply||semantic==0);
    }
}
