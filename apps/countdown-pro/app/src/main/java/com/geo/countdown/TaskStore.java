package com.geo.countdown;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.os.SystemClock;
import java.math.BigInteger;
import java.util.*;

/** Single local source of truth: one active countdown and permanent task history. */
final class TaskStore extends SQLiteOpenHelper {
    private static TaskStore instance;
    private final Context context;
    static synchronized TaskStore get(Context c) {
        if (instance==null) instance=new TaskStore(c.getApplicationContext());
        return instance;
    }
    private TaskStore(Context c) { super(c,"countdown_tasks.db",null,2); context=c; }
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks (id TEXT PRIMARY KEY, title TEXT NOT NULL, details TEXT NOT NULL,"
            +" seconds TEXT NOT NULL, status TEXT NOT NULL, remaining TEXT NOT NULL, end_wall TEXT NOT NULL,"
            +" end_elapsed TEXT NOT NULL, boot INTEGER NOT NULL, active INTEGER NOT NULL,"
            +" created INTEGER NOT NULL, updated INTEGER NOT NULL, finished INTEGER NOT NULL,"
            +" alarm_until INTEGER NOT NULL, rev INTEGER NOT NULL, synced_rev INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX active_task ON tasks(active)");
        db.execSQL("CREATE INDEX history_order ON tasks(created DESC)");
        createEvents(db);
    }
    public void onUpgrade(SQLiteDatabase db,int old,int current) {
        if(old==1 && current==2) createEvents(db);
        else throw new IllegalStateException("Unsupported database migration");
    }
    static final class Task {
        String id,title,details,status;
        BigInteger seconds,remaining,endWall,endElapsed;
        int boot;
        boolean active;
        long created,updated,finished,alarmUntil,revision,syncedRevision;
        Task(Cursor c) {
            id=c.getString(0); title=c.getString(1); details=c.getString(2);
            seconds=new BigInteger(c.getString(3)); status=c.getString(4);
            remaining=new BigInteger(c.getString(5)); endWall=new BigInteger(c.getString(6));
            endElapsed=new BigInteger(c.getString(7)); boot=c.getInt(8); active=c.getInt(9)!=0;
            created=c.getLong(10); updated=c.getLong(11); finished=c.getLong(12);
            alarmUntil=c.getLong(13); revision=c.getLong(14); syncedRevision=c.getLong(15);
        }
    }
    private Task one(SQLiteDatabase db,String where,String[] args) {
        try(Cursor c=db.query("tasks",null,where,args,null,null,"created DESC","1")) {
            return c.moveToFirst()?new Task(c):null;
        }
    }
    synchronized Task active() { return one(getReadableDatabase(),"active=1",null); }
    synchronized Task find(String id) { return one(getReadableDatabase(),"id=?",new String[]{id}); }
    synchronized List<Task> history() {
        List<Task> list=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("tasks",null,null,null,null,null,"created DESC, rowid DESC")) {
            while(c.moveToNext()) list.add(new Task(c));
        }
        return list;
    }
    private void deadline(ContentValues v,BigInteger rem) {
        v.put("remaining",rem.toString());
        v.put("end_wall",rem.add(BigInteger.valueOf(System.currentTimeMillis())).toString());
        v.put("end_elapsed",rem.add(BigInteger.valueOf(SystemClock.elapsedRealtime())).toString());
        v.put("boot",State.boot(context));
    }
    private void change(SQLiteDatabase db,Task t,ContentValues v) {
        v.put("updated",System.currentTimeMillis()); v.put("rev",t.revision+1);
        db.update("tasks",v,"id=?",new String[]{t.id});
    }
    private void deactivate(SQLiteDatabase db,Task t) {
        if(t==null) return;
        ContentValues v=new ContentValues(); v.put("active",0); v.put("alarm_until",0);
        if(!"COMPLETED".equals(t.status)){
            BigInteger rem=State.remaining(context,t);
            v.put("status","RUNNING".equals(t.status)&&rem.signum()==0?"COMPLETED":"STOPPED"); v.put("remaining",rem.toString());
            v.put("finished",System.currentTimeMillis());
            record(db,t.id,rem.signum()==0 && "RUNNING".equals(t.status)?"COMPLETED":"STOP",rem);
        }
        change(db,t,v);
    }
    private void insert(SQLiteDatabase db,String id,String title,String details,BigInteger seconds,
                        BigInteger rem,String status,long finished) {
        ContentValues v=new ContentValues();
        v.put("id",id);v.put("title",title);v.put("details",details);v.put("seconds",seconds.toString());
        v.put("status",status);v.put("active","SAVED".equals(status)?0:1);v.put("created",System.currentTimeMillis());
        v.put("updated",System.currentTimeMillis());v.put("finished",finished);v.put("alarm_until",0);
        v.put("rev",1);v.put("synced_rev",0);deadline(v,rem);
        db.insertOrThrow("tasks",null,v);
    }
    synchronized void start(BigInteger seconds) {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            deactivate(db,one(db,"active=1",null));
            String id=UUID.randomUUID().toString();
            insert(db,id,"","",seconds,SecondsMath.ms(seconds),"RUNNING",0);
            record(db,id,"START",SecondsMath.ms(seconds));
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    /** Persist a task before any timer or capture work; does not replace the current countdown. */
    synchronized String saveForLater(BigInteger seconds) {
        String id=UUID.randomUUID().toString();
        insert(getWritableDatabase(),id,"","",seconds,SecondsMath.ms(seconds),"SAVED",0);
        return id;
    }
    /** Activate the existing saved row atomically instead of creating a duplicate history item. */
    synchronized boolean startSaved(String id) {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            Task saved=one(db,"id=? AND active=0 AND status='SAVED'",new String[]{id});
            if(saved==null){db.setTransactionSuccessful();return false;}
            deactivate(db,one(db,"active=1",null));
            ContentValues v=new ContentValues();
            v.put("status","RUNNING");v.put("active",1);v.put("finished",0);v.put("alarm_until",0);
            deadline(v,SecondsMath.ms(saved.seconds));change(db,saved,v);
            record(db,saved.id,"START",SecondsMath.ms(saved.seconds));
            db.setTransactionSuccessful();return true;
        } finally {db.endTransaction();}
    }
    synchronized boolean apply(String action) {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            Task t=one(db,"active=1",null);
            if(t==null){db.setTransactionSuccessful();return false;}
            ContentValues v=new ContentValues();
            switch(action){
                case "pause":
                    if(!"RUNNING".equals(t.status) || State.remaining(context,t).signum()==0) return false;
                    v.put("remaining",State.remaining(context,t).toString());v.put("status","PAUSED");break;
                case "resume":
                    if(!"PAUSED".equals(t.status)) return false;
                    deadline(v,t.remaining);v.put("status","RUNNING");break;
                case "reset":
                    if("COMPLETED".equals(t.status)){
                        deactivate(db,t);
                        String newId=UUID.randomUUID().toString();
                        insert(db,newId,"","",t.seconds,SecondsMath.ms(t.seconds),"PAUSED",0);
                        record(db,newId,"RESET",SecondsMath.ms(t.seconds));
                        db.setTransactionSuccessful();return true;
                    }
                    v.put("remaining",SecondsMath.ms(t.seconds).toString());v.put("status","PAUSED");break;
                case "stop":
                    deactivate(db,t);db.setTransactionSuccessful();return true;
                case "complete":
                    if(!"RUNNING".equals(t.status) || State.remaining(context,t).signum()!=0)return false;
                    v.put("remaining","0");v.put("status","COMPLETED");
                    v.put("finished",System.currentTimeMillis());
                    v.put("alarm_until",System.currentTimeMillis()+alarmSeconds(context)*1000L);break;
                case "silence":
                    if(!"COMPLETED".equals(t.status) || t.alarmUntil==0)return false;
                    v.put("alarm_until",0);break;
                case "rebase":
                    if(!"RUNNING".equals(t.status) || t.boot==State.boot(context))return false;
                    deadline(v,State.remaining(context,t));break;
                case "clock_change":
                    if(!"RUNNING".equals(t.status))return false;
                    deadline(v,State.remaining(context,t));break;
                default:return false;
            }
            change(db,t,v);
            String event=SessionMath.eventFor(action);
            if(event!=null)record(db,t.id,event,"reset".equals(action)?State.remaining(context,t):State.remaining(context,one(db,"id=?",new String[]{t.id})));
            db.setTransactionSuccessful();return true;
        } finally {db.endTransaction();}
    }
    private boolean recovered;
    private void createEvents(SQLiteDatabase db){
        db.execSQL("CREATE TABLE events (id TEXT PRIMARY KEY, session_id TEXT NOT NULL, kind TEXT NOT NULL, wall INTEGER NOT NULL, remaining TEXT NOT NULL, screen_status TEXT NOT NULL, camera_status TEXT NOT NULL, screen_path TEXT NOT NULL DEFAULT '', camera_path TEXT NOT NULL DEFAULT '', screen_time INTEGER NOT NULL DEFAULT 0, camera_time INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX session_events ON events(session_id,wall)");
    }
    static final class Event {
        final String id,sessionId,kind,screenStatus,cameraStatus,screenPath,cameraPath;
        final long wall,screenTime,cameraTime;
        final BigInteger remaining;
        Event(Cursor c){
            id=c.getString(0);sessionId=c.getString(1);kind=c.getString(2);wall=c.getLong(3);
            remaining=new BigInteger(c.getString(4));screenStatus=c.getString(5);cameraStatus=c.getString(6);
            screenPath=c.getString(7);cameraPath=c.getString(8);screenTime=c.getLong(9);cameraTime=c.getLong(10);
        }
    }
    private void record(SQLiteDatabase db,String session,String kind,BigInteger remaining){
        String id=UUID.randomUUID().toString();
        boolean automatic=!kind.equals("MANUAL");
        boolean enabled=!automatic||(!kind.equals("STOP")&&!kind.equals("RESET"))||State.p(context).getBoolean("capture_extra",false);
        ContentValues v=new ContentValues();
        v.put("id",id);v.put("session_id",session);v.put("kind",kind);v.put("wall",System.currentTimeMillis());v.put("remaining",remaining.toString());
        v.put("screen_status",enabled&&State.p(context).getBoolean("capture_screen",false)?"QUEUED":"OFF");
        v.put("camera_status",enabled&&State.p(context).getBoolean("capture_camera",false)?"QUEUED":"OFF");
        db.insertOrThrow("events",null,v);
        // All timer transitions run on the main thread; dispatch after transaction commit.
        new android.os.Handler(android.os.Looper.getMainLooper()).post(()->CaptureService.dispatch(context,id));
    }
    synchronized void manual(){
        Task t=active();if(t!=null)record(getWritableDatabase(),t.id,"MANUAL",State.remaining(context,t));
    }
    synchronized Event event(String id){
        try(Cursor c=getReadableDatabase().query("events",null,"id=?",new String[]{id},null,null,null)){
            return c.moveToFirst()?new Event(c):null;
        }
    }
    synchronized List<Event> events(String session){
        List<Event> list=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("events",null,session==null?null:"session_id=?",session==null?null:new String[]{session},null,null,"rowid ASC")){
            while(c.moveToNext())list.add(new Event(c));
        }return list;
    }
    synchronized void result(String id,String type,String status,String path,long time){
        if(!type.equals("screen")&&!type.equals("camera"))throw new IllegalArgumentException("Capture type");
        ContentValues v=new ContentValues();v.put(type+"_status",status);
        v.put(type+"_path",path==null?"":path);v.put(type+"_time",time);
        getWritableDatabase().update("events",v,"id=?",new String[]{id});
    }
    private void recoverInterrupted(){
        SQLiteDatabase db=getWritableDatabase();
        for(String t:new String[]{"screen","camera"})db.execSQL("UPDATE events SET "+t+"_status='INTERRUPTED' WHERE "+t+"_status IN ('QUEUED','CAPTURING')");
    }
    static int alarmSeconds(Context c) {
        return Math.max(10,Math.min(120,State.p(c).getInt("repeat",30)*2));
    }
    /** Migrate the old single timer once; previous versions had no history. */
    synchronized void migrateLegacy() {
        SharedPreferences p=State.p(context);
        if(!p.getBoolean("offline_v21",false)){
            context.deleteSharedPreferences("sheets");
            p.edit().remove("draft_title").remove("draft_details").putBoolean("offline_v21",true).apply();
        }
        if(!recovered){recovered=true;recoverInterrupted();}
        if(p.getBoolean("tasks_migrated",false))return;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try {
            String mode=p.getString("mode","idle");
            long total=p.getLong("total",0);
            if(total>0 && !"idle".equals(mode) && one(db,"id=?",new String[]{"legacy-v1"})==null
                && one(db,"active=1",null)==null){
                long rem=p.getLong("remaining",total);
                // v1 saved no boot count/wall deadline. Restore the last saved remaining value, paused.
                String status="alarm".equals(mode)?"COMPLETED":"PAUSED";
                insert(db,"legacy-v1","Previous countdown","Imported from v1.0.0",
                    SecondsMath.seconds(BigInteger.valueOf(total)),
                    BigInteger.valueOf("COMPLETED".equals(status)?0:Math.max(0,rem)),status,
                    "COMPLETED".equals(status)?System.currentTimeMillis():0);
            }
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
        p.edit().putBoolean("tasks_migrated",true).commit();
    }
}
