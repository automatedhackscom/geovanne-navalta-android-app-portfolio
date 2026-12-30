package com.geo.facecam;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Local-first SQLite history of captured face-triggered and manual videos. */
public class RecordingStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "faceguard_cam.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE = "recordings";

    private static RecordingStore instance;

    public static final class Clip {
        public final String id;
        public final String title;
        public final String uriString;
        public final String triggerType; // AUTO or MANUAL
        public final String lens;        // FRONT or BACK
        public final long createdAtMs;
        public final long durationMs;
        public final int maxFaces;

        public Clip(String id, String title, String uriString, String triggerType,
                    String lens, long createdAtMs, long durationMs, int maxFaces) {
            this.id = id;
            this.title = title;
            this.uriString = uriString;
            this.triggerType = triggerType;
            this.lens = lens;
            this.createdAtMs = createdAtMs;
            this.durationMs = durationMs;
            this.maxFaces = maxFaces;
        }
    }

    public static synchronized RecordingStore get(Context context) {
        if (instance == null) {
            instance = new RecordingStore(context.getApplicationContext());
        }
        return instance;
    }

    private RecordingStore(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
            "CREATE TABLE " + TABLE + " (" +
            "id TEXT PRIMARY KEY," +
            "title TEXT NOT NULL," +
            "uri TEXT NOT NULL," +
            "trigger_type TEXT NOT NULL," +
            "lens TEXT NOT NULL," +
            "created_at INTEGER NOT NULL," +
            "duration_ms INTEGER NOT NULL," +
            "max_faces INTEGER NOT NULL" +
            ")"
        );
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Future schema migrations go here.
    }

    public void insertClip(String title, String uriString, String triggerType,
                           String lens, long createdAtMs, long durationMs, int maxFaces) {
        ContentValues cv = new ContentValues();
        cv.put("id", UUID.randomUUID().toString());
        cv.put("title", title == null || title.isBlank() ? "FaceGuard Clip" : title);
        cv.put("uri", uriString);
        cv.put("trigger_type", triggerType);
        cv.put("lens", lens);
        cv.put("created_at", createdAtMs);
        cv.put("duration_ms", Math.max(0L, durationMs));
        cv.put("max_faces", Math.max(0, maxFaces));
        getWritableDatabase().insert(TABLE, null, cv);
    }

    public List<Clip> listAll() {
        List<Clip> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query(
                TABLE, null, null, null, null, null, "created_at DESC")) {
            int iId = c.getColumnIndexOrThrow("id");
            int iTitle = c.getColumnIndexOrThrow("title");
            int iUri = c.getColumnIndexOrThrow("uri");
            int iTrig = c.getColumnIndexOrThrow("trigger_type");
            int iLens = c.getColumnIndexOrThrow("lens");
            int iCreated = c.getColumnIndexOrThrow("created_at");
            int iDur = c.getColumnIndexOrThrow("duration_ms");
            int iFaces = c.getColumnIndexOrThrow("max_faces");
            while (c.moveToNext()) {
                result.add(new Clip(
                    c.getString(iId),
                    c.getString(iTitle),
                    c.getString(iUri),
                    c.getString(iTrig),
                    c.getString(iLens),
                    c.getLong(iCreated),
                    c.getLong(iDur),
                    c.getInt(iFaces)
                ));
            }
        }
        return result;
    }

    public void deleteClip(String id) {
        getWritableDatabase().delete(TABLE, "id=?", new String[]{id});
    }
}
