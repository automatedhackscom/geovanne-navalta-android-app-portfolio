package com.geo.geoflow;

import android.view.accessibility.AccessibilityNodeInfo;
import android.os.Build;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;

/** Only metadata/labels in the active target window; no message capture or screenshots. */
final class SocialNodes implements AutoCloseable {
    private final String pkg;
    private final AccessibilityNodeInfo root;
    private final ArrayDeque<AccessibilityNodeInfo> nodes=new ArrayDeque<>();
    private boolean overflow;
    private Boolean blockedCache,feedCache;
    private String feedCacheTab;
    SocialNodes(AccessibilityNodeInfo root,String pkg){
        this.pkg=pkg;this.root=root;
        if(root==null || !owned(root))return;
        nodes.add(root);
        ArrayDeque<AccessibilityNodeInfo> queue=new ArrayDeque<>();
        queue.add(root);
        while(!queue.isEmpty()){
            AccessibilityNodeInfo n=queue.removeFirst();
            for(int i=0;i<n.getChildCount();i++){
                if(nodes.size()>=1200){overflow=true;return;}
                AccessibilityNodeInfo c=n.getChild(i);
                if(c==null)continue;
                if(!owned(c)){c.recycle();continue;}
                queue.addLast(c);nodes.addLast(c);
            }
        }
    }
    boolean active(){return root!=null && owned(root);}
    int windowId(){return active()?root.getWindowId():-1;}
    boolean blocked(){
        if(blockedCache!=null)return blockedCache;
        if(!active())return blockedCache=true;
        for(AccessibilityNodeInfo n:nodes){
            if(!visible(n))continue;
            String id=n.getViewIdResourceName();id=id==null?"":id.toLowerCase(Locale.ROOT);
            if((n.isEditable()&&n.isFocused())||id.contains("comment_sheet")||
                    id.contains("comments_sheet")||id.contains("comments_panel")||
                    id.contains("comment_dialog")||id.contains("comment_input")||
                    (n.getClassName()!=null&&n.getClassName().toString().endsWith("Dialog")))return blockedCache=true;
        }
        return blockedCache=false;
    }
    String diagnostic(String tab){
        return "active="+active()+" nodes="+nodes.size()+" overflow="+overflow+
                " blocked="+blocked()+" feed="+hasFeed(tab)+" window="+windowId();
    }
    private boolean owned(AccessibilityNodeInfo n){
        return n!=null && n.getPackageName()!=null && pkg.contentEquals(n.getPackageName());
    }
    private boolean visible(AccessibilityNodeInfo n){return owned(n)&&n.isVisibleToUser()&&n.isEnabled();}
    private boolean nav(AccessibilityNodeInfo n,String tab){
        return SocialPlan.navigation(n.getText(),tab)||SocialPlan.navigation(n.getContentDescription(),tab);
    }
    private boolean play(AccessibilityNodeInfo n,boolean pause){
        // Ignore caption text: player controls normally expose a content description or button label.
        return SocialPlan.playback(n.getContentDescription(),pause) ||
                (n.getClassName()!=null && n.getClassName().toString().endsWith("Button") &&
                        SocialPlan.playback(n.getText(),pause));
    }
    boolean hasFeed(String tab){
        if(feedCache!=null&&tab.equals(feedCacheTab))return feedCache;
        feedCacheTab=tab;feedCache=detectFeed(tab);return feedCache;
    }
    private boolean detectFeed(String tab){
        if(!active()||overflow||blocked())return false;
        boolean container=false, selected=false, like=false, comment=false, share=false, dislike=false;
        for(AccessibilityNodeInfo n:nodes){
            if(!visible(n))continue;
            String id=n.getViewIdResourceName();
            id=id==null?"":id.toLowerCase(Locale.ROOT);
            // Known name patterns only; require player-specific UI evidence as well.
            if(id.contains("reel_player")||id.contains("shorts_player")||
                    id.contains("reels_player")||id.contains("reel_video")||id.contains("shorts_video")||id.contains("reel_watch")||id.contains("reels_viewer")||id.contains("shorts_container")||id.contains("reel_recycler")||id.contains("reels_surface")||id.contains("reel_watch_fragment"))
                container=true;
            if(nav(n,tab)&&(n.isSelected()||(Build.VERSION.SDK_INT>=28&&n.isHeading())||
                    (Build.VERSION.SDK_INT>=30&&SocialPlan.exact(n.getStateDescription(),"selected","napili"))))selected=true;
            String d=SocialPlan.normal(n.getContentDescription());
            if(d.isEmpty()&&(n.isClickable()||n.getClassName()!=null&&n.getClassName().toString().endsWith("Button")))
                d=SocialPlan.normal(n.getText());
            if(SocialPlan.exact(d,"like","like this video","like video","like this reel","unlike","remove like") ||
                    d.startsWith("like this video,") || d.startsWith("like this reel,") || d.startsWith("like,") || d.matches("[\\d.,kmb ]+ likes?") || id.endsWith("/like_button"))like=true;
            if(SocialPlan.exact(d,"dislike","dislike this video","remove dislike")||d.startsWith("dislike this video,")||id.endsWith("/dislike_button"))dislike=true;
            if(SocialPlan.exact(d,"comment","comments","view comments","open comments")||d.startsWith("comments,")||d.startsWith("comment,")||
                    d.matches("[\\d.,kmb ]+ comments?")||id.endsWith("/comment_button")||id.endsWith("/comments_button"))comment=true;
            if(SocialPlan.exact(d,"share","share video","share reel","share this video","share this reel")||d.startsWith("share,")||id.endsWith("/share_button"))share=true;
        }
        if(SocialPlan.YOUTUBE.equals(pkg))return (container || selected) && (like || dislike) && (share || comment);
        return (container || selected) && (like || comment) && share;
    }
    boolean clickTab(String tab){return !blocked()&&clickUnique(n->nav(n,tab));}
    boolean clickPlayback(boolean pause){return clickUnique(n->play(n,pause));}
    boolean hasPlayback(boolean pause){
        for(AccessibilityNodeInfo n:nodes)if(visible(n)&&play(n,pause))return true;
        return false;
    }
    private interface Match {boolean accepts(AccessibilityNodeInfo n);}
    private boolean clickUnique(Match match){
        if(!active()||overflow)return false;
        HashSet<AccessibilityNodeInfo> targets=new HashSet<>();
        try{
            for(AccessibilityNodeInfo n:nodes){
                if(!visible(n)||!match.accepts(n))continue;
                AccessibilityNodeInfo a=AccessibilityNodeInfo.obtain(n);
                for(int depth=0;a!=null&&depth<5;depth++){
                    if(!visible(a)||a.getWindowId()!=root.getWindowId()){
                        a.recycle();a=null;break;
                    }
                    if(a.isClickable()){
                        if(!targets.add(a))a.recycle();
                        a=null;break;
                    }
                    AccessibilityNodeInfo p=a.getParent();a.recycle();a=p;
                }
                if(a!=null)a.recycle();
            }
            if(targets.size()!=1)return false;
            AccessibilityNodeInfo n=targets.iterator().next();
            return n.refresh()&&visible(n)&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }finally{for(AccessibilityNodeInfo n:targets)n.recycle();}
    }
    @Override public void close(){
        for(AccessibilityNodeInfo n:nodes)n.recycle();
        if(nodes.isEmpty()&&root!=null)root.recycle();
        nodes.clear();
    }
}
