package com.geo.smsautomation;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;

final class Store extends SQLiteOpenHelper {
    private static Store instance;
    private final Context context;
    static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }
    private Store(Context c) { super(c,"sms_queue.db",null,1); context=c; }
    @Override public void onConfigure(SQLiteDatabase d) { d.setForeignKeyConstraintsEnabled(true); }
    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE batch (id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT NOT NULL, due INTEGER NOT NULL, created INTEGER NOT NULL)");
        d.execSQL("CREATE TABLE msg (id INTEGER PRIMARY KEY AUTOINCREMENT, batch_id INTEGER NOT NULL REFERENCES batch(id), number TEXT NOT NULL, state TEXT NOT NULL DEFAULT 'QUEUED', attempted INTEGER NOT NULL DEFAULT 0, parts INTEGER NOT NULL DEFAULT 0, detail TEXT NOT NULL DEFAULT '', UNIQUE(batch_id,number))");
        d.execSQL("CREATE INDEX queue_idx ON msg(state,batch_id)");
        d.execSQL("CREATE INDEX attempt_idx ON msg(attempted)");
        d.execSQL("CREATE TABLE part (msg_id INTEGER NOT NULL REFERENCES msg(id), idx INTEGER NOT NULL, result INTEGER NOT NULL, PRIMARY KEY(msg_id,idx))");
        d.execSQL("CREATE TABLE blocked (number TEXT PRIMARY KEY)");
    }
    @Override public void onUpgrade(SQLiteDatabase d,int old,int next) { throw new IllegalStateException("No migration"); }
    static long scalar(SQLiteDatabase d,String sql,String... args) {
        try(Cursor c=d.rawQuery(sql,args)) { return c.moveToFirst() && !c.isNull(0) ? c.getLong(0) : 0; }
    }
    boolean blocked(String n) { return scalar(getReadableDatabase(),"SELECT COUNT(*) FROM blocked WHERE number=?",n)>0; }
    long addBatch(Collection<String> numbers,String body,long due) {
        if(numbers.isEmpty() || numbers.size()>Preferences.get(context).batch) throw new IllegalArgumentException("Batch size");
        SQLiteDatabase d=getWritableDatabase(); d.beginTransaction();
        try {
            ContentValues b=new ContentValues(); b.put("body",body);b.put("due",due);b.put("created",System.currentTimeMillis());
            long id=d.insertOrThrow("batch",null,b);
            int added=0;
            for(String n:numbers) {
                if(blocked(n)) continue;
                ContentValues v=new ContentValues();v.put("batch_id",id);v.put("number",n);d.insertOrThrow("msg",null,v);added++;
            }
            if(added==0) throw new IllegalArgumentException("All recipients are blocked");
            d.setTransactionSuccessful();return id;
        } finally { d.endTransaction(); }
    }
    void cancel(long batch) {
        getWritableDatabase().execSQL("UPDATE msg SET state='CANCELED',detail='Canceled by user' WHERE batch_id=? AND state='QUEUED'",new Object[]{batch});
    }
    void block(String n) {
        SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
        try {ContentValues v=new ContentValues();v.put("number",n);d.insertWithOnConflict("blocked",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            d.execSQL("UPDATE msg SET state='CANCELED',detail='Blocked recipient' WHERE number=? AND state='QUEUED'",new Object[]{n});d.setTransactionSuccessful();
        } finally {d.endTransaction();}
    }
    void unblock(String n) {getWritableDatabase().delete("blocked","number=?",new String[]{n});}
    Cursor blocks(){return getReadableDatabase().rawQuery("SELECT number FROM blocked ORDER BY number",null);}
    void expire(long now) {getWritableDatabase().execSQL("UPDATE msg SET state='UNKNOWN', detail='No complete modem callback; not retried' WHERE state='SUBMITTED' AND attempted<=?",new Object[]{now-Rules.TIMEOUT});}
    long nextDue(long now) {
        SQLiteDatabase d=getReadableDatabase();
        long due=scalar(d,"SELECT MIN(batch.due) FROM msg JOIN batch ON batch.id=msg.batch_id WHERE msg.state='QUEUED'");
        long pending=scalar(d,"SELECT MIN(attempted) FROM msg WHERE state='SUBMITTED'");
        Pace p=Preferences.get(context);
        if(p.paused) due=0;
        if(due>0) due=Math.max(due,allowedAt(d,now,p));
        if(pending>0) {long expiration=pending+Rules.TIMEOUT;due=due==0?expiration:Math.min(due,expiration);}
        return due;
    }
    private long allowedAt(SQLiteDatabase d,long now,Pace p){
        long due=scalar(d,"SELECT MAX(attempted) FROM msg")+p.gap();
        due=Math.max(due,window(d,now,60_000L,p.minute));
        due=Math.max(due,window(d,now,Rules.HOUR,p.hour));
        return Math.max(due,window(d,now,Rules.DAY,p.day));
    }
    private long window(SQLiteDatabase d,long now,long duration,int max) {
        String cutoff=Long.toString(now-duration);
        long oldest=scalar(d,"SELECT attempted FROM msg WHERE attempted>? ORDER BY attempted DESC LIMIT 1 OFFSET "+(max-1),cutoff);
        return oldest==0?0:oldest+duration;
    }
    static final class Item {long id;String number,body; Item(long i,String n,String b){id=i;number=n;body=b;}}
    Item eligible(long now) {
        SQLiteDatabase d=getReadableDatabase();
        Pace p=Preferences.get(context);
        if(p.paused || allowedAt(d,now,p)>now)return null;
        try(Cursor c=d.rawQuery("SELECT msg.id,msg.number,batch.body FROM msg JOIN batch ON batch.id=msg.batch_id WHERE msg.state='QUEUED' AND batch.due<=? ORDER BY batch.due,msg.id LIMIT 1",new String[]{Long.toString(now)})) {
            return c.moveToFirst()?new Item(c.getLong(0),c.getString(1),c.getString(2)):null;
        }
    }
    boolean claim(long id,int parts,long now){ContentValues v=new ContentValues();v.put("state","SUBMITTED");v.put("attempted",now);v.put("parts",parts);v.put("detail","Waiting for modem result");return getWritableDatabase().update("msg",v,"id=? AND state='QUEUED'",new String[]{Long.toString(id)})==1;}
    void fail(long id,String reason){getWritableDatabase().execSQL("UPDATE msg SET state='FAILED',detail=? WHERE id=? AND state IN ('QUEUED','SUBMITTED')",new Object[]{reason,id});}
    void callback(long id,int idx,int result){
        SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
        try {
            int total;String key=Long.toString(id);
            try(Cursor c=d.rawQuery("SELECT parts FROM msg WHERE id=? AND state IN ('SUBMITTED','UNKNOWN')",new String[]{key})){if(!c.moveToFirst())return;total=c.getInt(0);}
            if(idx<0 || idx>=total)return;
            ContentValues v=new ContentValues();v.put("msg_id",id);v.put("idx",idx);v.put("result",result);d.insertWithOnConflict("part",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            long count=scalar(d,"SELECT COUNT(*) FROM part WHERE msg_id=?",key);
            if(count==total){long bad=scalar(d,"SELECT COUNT(*) FROM part WHERE msg_id=? AND result<>-1",key);String detail=bad==0?"All parts accepted by modem (not delivery proof)":bad+" of "+total+" parts failed";
                if(bad>0)detail+="; code "+scalar(d,"SELECT result FROM part WHERE msg_id=? AND result<>-1 LIMIT 1",key);
                d.execSQL("UPDATE msg SET state=?,detail=? WHERE id=?",new Object[]{bad==0?"SENT":"FAILED",detail,id});}
            d.setTransactionSuccessful();
        }finally{d.endTransaction();}
    }
    Cursor batches(){return getReadableDatabase().rawQuery("SELECT b.id,b.body,b.due,COUNT(m.id),SUM(CASE WHEN m.state='QUEUED' THEN 1 ELSE 0 END),SUM(CASE WHEN m.state='SENT' THEN 1 ELSE 0 END),SUM(CASE WHEN m.state IN ('FAILED','UNKNOWN') THEN 1 ELSE 0 END),SUM(CASE WHEN m.state='SUBMITTED' THEN 1 ELSE 0 END),SUM(CASE WHEN m.state='CANCELED' THEN 1 ELSE 0 END) FROM batch b JOIN msg m ON m.batch_id=b.id GROUP BY b.id ORDER BY b.id DESC LIMIT 100",null);}
    Cursor details(long id){return getReadableDatabase().rawQuery("SELECT number,state,detail FROM msg WHERE batch_id=? ORDER BY id",new String[]{Long.toString(id)});}
    long count(String state){return scalar(getReadableDatabase(),"SELECT COUNT(*) FROM msg WHERE state=?",state);}
}
