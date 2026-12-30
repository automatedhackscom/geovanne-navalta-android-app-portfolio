package com.geo.geoflow;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.NotificationChannel;
import android.app.PendingIntent;
import android.app.Person;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Uses only Messenger-owned notification RemoteInput; never opens or scrapes conversation screens. */
public final class MessengerReplies extends NotificationListenerService {
    static MessengerReplies instance;
    static final String CHANNEL="geoflow_auto_reply";
    static final int STATUS_ID=8045;
    static final String TAG="GeoFlowMessenger";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ReplyPolicy policy=new ReplyPolicy();
    private final ReplySchedule schedule=new ReplySchedule();
    private final Set<String> atEnable=new HashSet<>();
    private long enabledWall;
    private ReplyTemplates templates;
    private boolean basicMode;
    private long received,eligible,sent,failed,skipped;
    private String status="Auto-reply off.", lastCheck="Wala pang Messenger notification.";
    private long checkedAt;
    private final Runnable expire=()->disable("Nag-expire ang auto-reply session.");

    static final class Candidate {
        final String key,thread,event,title,format;
        final long time;
        final PendingIntent action;
        final RemoteInput input;
        Candidate(String key,String thread,String event,String title,long time,PendingIntent action,RemoteInput input,String format){
            this.key=key;this.thread=thread;this.event=event;this.title=title;this.time=time;
            this.action=action;this.input=input;this.format=format;
        }
    }
    private static final class Scan {
        final Candidate candidate;
        final String reason;
        Scan(Candidate c,String r){candidate=c;reason=r;}
    }
    private static Scan rejected(String reason){return new Scan(null,reason);}
    @Override public void onListenerConnected(){
        super.onListenerConnected();instance=this;
        if(!enabled())disable("Ready · notification listener connected. Enable / Apply para magsimula.");
        Log.i(TAG,"Listener connected");
    }
    @Override public void onListenerDisconnected(){
        disable("Notification listener disconnected. Reconnect at Enable / Apply ulit.");
        if(instance==this)instance=null;
        super.onListenerDisconnected();
        try{requestRebind(new ComponentName(this,MessengerReplies.class));}
        catch(RuntimeException ex){Log.w(TAG,"Listener rebind unavailable");}
    }
    @Override public void onDestroy(){
        disable("Notification service stopped.");if(instance==this)instance=null;super.onDestroy();
    }
    boolean enabled(){return schedule.active(SystemClock.elapsedRealtime());}
    String sessionLabel(){
        if(!enabled())return "Off";
        return (schedule.unlimited()?"Until turned off":schedule.remainingMinutes(SystemClock.elapsedRealtime())+" min left")
                +" · "+schedule.intervalMinutes()+" min cooldown";
    }
    String status(){return status;}
    String diagnostics(){
        return "Notification listener: Connected\nSession: "+sessionLabel()+
                "\nMessenger events: "+received+"  |  Compatible: "+eligible+
                "\nActions accepted: "+sent+"  |  Failed: "+failed+"  |  Skipped: "+skipped+
                "\nLast check: "+lastCheck+(checkedAt==0?"":" ("+new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT).format(new java.util.Date(checkedAt))+")")+"\nLast status: "+status;
    }
    private void record(String reason){
        lastCheck=reason;checkedAt=System.currentTimeMillis();Log.i(TAG,reason); // no sender, message, thread ID or template in logs
    }
    private void skip(String reason){skipped++;status=reason;record(reason);}
    private void verifyStatusNotification(){
        NotificationManager manager=getSystemService(NotificationManager.class);
        NotificationChannel channel=manager==null?null:manager.getNotificationChannel(CHANNEL);
        if(manager==null||!manager.areNotificationsEnabled()||channel==null||
                channel.getImportance()==NotificationManager.IMPORTANCE_NONE)
            disable("Na-disable ang GeoFlow status notification.");
    }

    boolean enable(List<String> messages,int durationMinutes,int intervalMinutes,boolean allowBasic){
        if(Build.VERSION.SDK_INT<30||durationMinutes<0||intervalMinutes<1||instance!=this)return false;
        final ReplyTemplates next;
        try{next=new ReplyTemplates(messages);}catch(IllegalArgumentException e){return false;}
        NotificationManager manager=getSystemService(NotificationManager.class);
        if(manager==null||!manager.areNotificationsEnabled())return false;
        try{
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"GeoFlow auto-reply",NotificationManager.IMPORTANCE_LOW));
            NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
            if(channel==null||channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
        }catch(RuntimeException e){return false;}
        // Snapshot existing events before enabling: never reply to messages already visible on Apply.
        atEnable.clear();
        try{
            StatusBarNotification[] active=getActiveNotifications();
            if(active!=null)for(StatusBarNotification s:active){
                Scan scan=read(s,allowBasic);
                if(scan.candidate!=null)atEnable.add(scan.candidate.event);
            }
        }catch(RuntimeException ex){Log.w(TAG,"Could not snapshot active notifications");}
        templates=next;basicMode=allowBasic;enabledWall=System.currentTimeMillis();
        received=eligible=sent=failed=skipped=0;
        lastCheck="Waiting for a new Messenger notification.";checkedAt=0;
        schedule.start(durationMinutes,intervalMinutes,SystemClock.elapsedRealtime());
        main.removeCallbacks(expire);
        if(durationMinutes>0)main.postDelayed(expire,durationMinutes*60_000L);
        status="Ready · "+templates.size()+" reply template(s)";
        try{
            PendingIntent open=PendingIntent.getActivity(this,8046,new Intent(this,SocialActivity.class)
                    .putExtra("messenger",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            PendingIntent stop=PendingIntent.getBroadcast(this,8047,new Intent(this,ReplyStopReceiver.class),
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification notification=new Notification.Builder(this,CHANNEL)
                    .setSmallIcon(R.drawable.ic_reply_status)
                    .setContentTitle("GeoFlow auto-reply active")
                    .setContentText("Incoming messages · "+sessionLabel())
                    .setContentIntent(open).setDeleteIntent(stop).setOngoing(true).setOnlyAlertOnce(true)
                    .addAction(new Notification.Action.Builder(null,"Turn off",stop).build()).build();
            manager.notify(STATUS_ID,notification);
            return true;
        }catch(RuntimeException ex){disable("Hindi maipakita ang auto-reply status notification.");return false;}
    }
    void disable(String why){
        main.removeCallbacks(expire);schedule.stop();templates=null;atEnable.clear();status=why;
        NotificationManager manager=getSystemService(NotificationManager.class);
        if(manager!=null)manager.cancel(STATUS_ID);
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn){
        if(sbn==null||!SocialPlan.MESSENGER.equals(sbn.getPackageName()))return;
        // On API 30+ callbacks arrive on the main thread. The posted notification itself is
        // authoritative; immediately re-querying the active list can race publisher updates.
        received++;
        try{
            Scan scan=read(sbn,basicMode);
            record(scan.reason);
            if(scan.candidate!=null)eligible++;
            if(!enabled()){
                if(templates!=null)disable("Nag-expire ang auto-reply session.");
                return;
            }
            verifyStatusNotification();
            if(!enabled()||templates==null)return;
            Candidate c=scan.candidate;
            if(c==null){skip(scan.reason);return;}
            if(c.time<enabledWall||atEnable.contains(c.event)){
                skip("Ignored: notification existed before Apply.");return;
            }
            long age=System.currentTimeMillis()-c.time;
            ReplyPolicy.Decision decision=policy.reserveAuto(c.thread,c.event,age,SystemClock.elapsedRealtime(),schedule.cooldownMillis());
            if(decision!=ReplyPolicy.Decision.ACCEPTED){
                switch(decision){
                    case CONVERSATION_WAIT:skip("Cooldown: "+schedule.intervalMinutes()+" min bawat chat.");break;
                    case GLOBAL_WAIT:skip("Cooldown: 1 min minimum sa lahat ng chats.");break;
                    case DUPLICATE:skip("Ignored: duplicate notification update.");break;
                    case STALE:skip("Ignored: old or invalid notification time.");break;
                    default:skip("Ignored: reply tracking full.");break;
                }
                return;
            }
            int used=templates.position(),total=templates.size();
            String error=dispatch(c,templates.current());
            if(error==null){
                sent++;templates.advance();status="Reply action accepted · "+sent+" · template "+used+"/"+total;
                record("Action accepted ("+c.format+"); Messenger delivery not verified.");
            }else{
                failed++;status=error;record(error);
            }
        }catch(RuntimeException ex){failed++;status="Notification processing error: "+ex.getClass().getSimpleName();record(status);}
    }

    private Candidate find(String key){
        StatusBarNotification[] active=getActiveNotifications(new String[]{key});
        if(active!=null)for(StatusBarNotification s:active){
            if(key.equals(s.getKey()))return read(s,true).candidate;
        }
        return null;
    }
    // Manual reply remains an explicit user-selected action, with its existing rate limits.
    ArrayList<Candidate> candidates(){
        ArrayList<Candidate> out=new ArrayList<>();
        try{
            StatusBarNotification[] active=getActiveNotifications();
            if(active!=null)for(StatusBarNotification s:active){
                Candidate c=read(s,true).candidate;
                if(c!=null)out.add(c);
            }
            out.sort((a,b)->Long.compare(b.time,a.time));
        }catch(RuntimeException ex){status="Hindi mabasa ang notification access.";}
        return out;
    }
    String inspectActive(){
        int count=0,ok=0;StringBuilder details=new StringBuilder();
        try{
            StatusBarNotification[] active=getActiveNotifications();
            if(active!=null)for(StatusBarNotification s:active){
                if(!SocialPlan.MESSENGER.equals(s.getPackageName()))continue;
                count++;Scan scan=read(s,basicMode);
                if(scan.candidate!=null)ok++;
                if(count<=12)details.append("\n").append(count).append(". ").append(scan.reason);
            }
            return "Active Messenger notifications: "+count+"\nCompatible: "+ok+(count==0?"\nWalang active Messenger notification.":details.toString())+
                    "\nRead-only check; no reply sent.\n\n"+diagnostics();
        }catch(RuntimeException e){return "Scan failed: "+e.getClass().getSimpleName()+"\n"+diagnostics();}
    }
    boolean manual(Candidate chosen,String message){
        if(chosen==null||!ReplyPolicy.validTemplate(message))return false;
        try{
            Candidate active=find(chosen.key);
            if(active==null||!chosen.event.equals(active.event))return false;
            if(!policy.reserve(active.thread,active.event,System.currentTimeMillis()-active.time,SystemClock.elapsedRealtime()))return false;
            String error=dispatch(active,message.trim());
            status=error==null?"Manual reply action accepted.":error;
            return error==null;
        }catch(RuntimeException ex){status="Hindi naisagawa ang reply action.";return false;}
    }

    private Scan read(StatusBarNotification s,boolean allowBasic){
        if(s==null||!SocialPlan.MESSENGER.equals(s.getPackageName()))return rejected("Not Messenger.");
        Notification n=s.getNotification();
        if(n==null)return rejected("Ignored: no notification payload.");
        if((n.flags&Notification.FLAG_GROUP_SUMMARY)!=0)return rejected("Ignored: grouped notification summary, not a chat.");
        if(Build.VERSION.SDK_INT<30||n.extras==null)return rejected("Ignored: notification metadata unavailable.");
        Bundle e=n.extras;
        Boolean group=e.containsKey(Notification.EXTRA_IS_GROUP_CONVERSATION)?
                e.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION):null;
        if(Boolean.TRUE.equals(group))return rejected("Ignored: group conversation.");
        // Messenger may leave the semantic action/title unset or localize it. A unique
        // Messenger-owned free-form RemoteInput is enough when its semantic is unspecified.
        Notification.Action selected=null;RemoteInput input=null;
        int bestPriority=0;boolean ambiguous=false;
        if(n.actions!=null)for(Notification.Action a:n.actions){
            if(a==null||a.actionIntent==null)continue;
            boolean owned=SocialPlan.MESSENGER.equals(a.actionIntent.getCreatorPackage());
            int semantic=a.getSemanticAction();
            boolean named=SocialPlan.exact(a.title,"reply","reply to message","quick reply","tumugon","sumagot","sagot");
            RemoteInput[] inputs=a.getRemoteInputs();
            if(inputs==null)continue;
            for(RemoteInput r:inputs){
                if(r==null||!ReplyNotificationRules.eligibleAction(owned,r.getAllowFreeFormInput(),
                        semantic==Notification.Action.SEMANTIC_ACTION_REPLY,named,semantic))continue;
                int priority=semantic==Notification.Action.SEMANTIC_ACTION_REPLY?3:named?2:1;
                if(priority>bestPriority){
                    bestPriority=priority;selected=a;input=r;ambiguous=false;
                }else if(priority==bestPriority)ambiguous=true;
            }
        }
        if(selected==null)return rejected("Ignored: no Messenger-owned free-form Reply action.");
        if(ambiguous)return rejected("Ignored: multiple possible direct-reply inputs.");
        if(Build.VERSION.SDK_INT>=31&&selected.actionIntent.isImmutable())
            return rejected("Ignored: Messenger Reply action is immutable (cannot attach reply).");

        CharSequence title=e.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence conversation=e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
        Parcelable[] raw=e.getParcelableArray(Notification.EXTRA_MESSAGES);
        List<Notification.MessagingStyle.Message> messages=raw==null?Collections.emptyList():
                Notification.MessagingStyle.Message.getMessagesFromBundleArray(raw);
        long time;
        String sender,format;
        if(!messages.isEmpty()){
            // Android MessagingStyle documents null sender as the local user.
            Notification.MessagingStyle.Message newest=messages.get(messages.size()-1);
            Person from=newest.getSenderPerson();
            Person me=e.getParcelable(Notification.EXTRA_MESSAGING_PERSON);
            CharSequence name=from==null?newest.getSender():from.getName();
            if(!ReplyNotificationRules.nonblank(name))return rejected("Ignored: outgoing or unidentified sender.");
            if(me!=null&&ReplyNotificationRules.sameIdentity(from==null?null:from.getKey(),me.getKey(),
                    from==null?null:from.getUri(),me.getUri(),name,me.getName()))
                return rejected("Ignored: outgoing/self message.");
            if(!ReplyNotificationRules.likelyOneToOne(group,conversation,title,name))
                return rejected("Ignored: one-to-one chat cannot be verified.");
            // With missing local Person, require the incoming sender to match chat title.
            if(me==null&&!ReplyNotificationRules.sameName(title,name)&&
                    !ReplyNotificationRules.sameName(conversation,name))
                return rejected("Ignored: local user identity missing and sender/title differ.");
            if(group==null){
                for(Notification.MessagingStyle.Message row:messages){
                    Person participant=row.getSenderPerson();
                    CharSequence participantName=participant==null?row.getSender():participant.getName();
                    if(!ReplyNotificationRules.nonblank(participantName))continue;
                    boolean local=me!=null&&ReplyNotificationRules.sameIdentity(
                            participant==null?null:participant.getKey(),me.getKey(),
                            participant==null?null:participant.getUri(),me.getUri(),participantName,me.getName());
                    if(!local&&!ReplyNotificationRules.sameName(name,participantName))
                        return rejected("Ignored: multiple unverified chat participants.");
                }
            }
            sender=name.toString();time=ReplyNotificationRules.messageTime(newest.getTimestamp(),n.when);
            format=group==null||me==null?"MessagingStyle compatibility":"MessagingStyle";
        }else{
            // Legacy/custom notifications lack reliable sender metadata. Only opt in after
            // user confirmation; explicit group/outgoing-reply-history signals still block.
            if(!allowBasic)return rejected("Basic notification: enable Basic notification compatibility if desired.");
            if(!Notification.CATEGORY_MESSAGE.equals(n.category)||!ReplyNotificationRules.nonblank(title))
                return rejected("Ignored: basic notification is not an identifiable message.");
            if(ReplyNotificationRules.nonblank(conversation)&&!ReplyNotificationRules.sameName(conversation,title))
                return rejected("Ignored: basic notification may be a group chat.");
            CharSequence[] history=e.getCharSequenceArray(Notification.EXTRA_REMOTE_INPUT_HISTORY);
            if(history!=null&&history.length>0)return rejected("Ignored: basic notification contains outgoing reply history.");
            sender=title.toString();time=n.when;
            // A stable publisher timestamp is required; repost time alone could create a reply loop.
            if(time<=0)return rejected("Ignored: basic notification has no stable message timestamp.");
            format="Basic compatibility";
        }
        if(!ReplyNotificationRules.fresh(time,System.currentTimeMillis()))return rejected("Ignored: message time is old or invalid.");
        String shortcut=n.getShortcutId();
        String thread=shortcut==null||shortcut.isEmpty()?s.getKey():s.getPackageName()+":"+s.getUser().hashCode()+":"+shortcut;
        String event=thread+":"+time;
        return new Scan(new Candidate(s.getKey(),thread,event,sender,time,selected.actionIntent,input,format),
                "Eligible: "+format+" · direct Reply action available.");
    }

    /** Null means PendingIntent accepted by Android, not verified delivery. */
    private String dispatch(Candidate c,String text){
        try{
            Intent intent=new Intent();
            Bundle data=new Bundle();data.putCharSequence(c.input.getResultKey(),text);
            RemoteInput.addResultsToIntent(new RemoteInput[]{c.input},intent,data);
            if(Build.VERSION.SDK_INT>=28)RemoteInput.setResultsSource(intent,RemoteInput.SOURCE_FREE_FORM_INPUT);
            c.action.send(this,0,intent);
            return null;
        }catch(PendingIntent.CanceledException e){return "Reply failed: Messenger action canceled. No retry.";}
        catch(RuntimeException e){return "Reply failed: "+e.getClass().getSimpleName()+". No retry.";}
    }
}
