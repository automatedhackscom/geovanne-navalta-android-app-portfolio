package com.geo.facecam;

import android.content.Context;
import android.content.SharedPreferences;

/** Central preferences store mirroring the reference project's State utility. */
public final class Prefs {
    private static final String NAME = "faceguard_cam_prefs";

    public static final String KEY_AUTO_RECORD = "auto_record";
    public static final String KEY_CLIP_SECONDS = "clip_seconds";          // 0 = continuous while face visible
    public static final String KEY_COOLDOWN_SECONDS = "cooldown_seconds";
    public static final String KEY_MIN_FACE_RATIO = "min_face_ratio";      // 0.08f..0.25f
    public static final String KEY_RECORD_AUDIO = "record_audio";
    public static final String KEY_SHOW_OVERLAY = "show_overlay";
    public static final String KEY_KEEP_SCREEN_ON = "keep_screen_on";
    public static final String KEY_USE_FRONT_CAMERA = "use_front_camera";
    public static final String KEY_VIDEO_QUALITY_FHD = "video_quality_fhd";

    private Prefs() {}

    public static SharedPreferences of(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static boolean isAutoRecord(Context ctx) {
        return of(ctx).getBoolean(KEY_AUTO_RECORD, true);
    }

    public static int clipSeconds(Context ctx) {
        return of(ctx).getInt(KEY_CLIP_SECONDS, 10);
    }

    public static int cooldownSeconds(Context ctx) {
        return of(ctx).getInt(KEY_COOLDOWN_SECONDS, 5);
    }

    public static float minFaceRatio(Context ctx) {
        return of(ctx).getFloat(KEY_MIN_FACE_RATIO, 0.12f);
    }

    public static boolean recordAudio(Context ctx) {
        return of(ctx).getBoolean(KEY_RECORD_AUDIO, true);
    }

    public static boolean showOverlay(Context ctx) {
        return of(ctx).getBoolean(KEY_SHOW_OVERLAY, true);
    }

    public static boolean keepScreenOn(Context ctx) {
        return of(ctx).getBoolean(KEY_KEEP_SCREEN_ON, true);
    }

    public static boolean useFrontCamera(Context ctx) {
        return of(ctx).getBoolean(KEY_USE_FRONT_CAMERA, true);
    }

    public static boolean videoQualityFhd(Context ctx) {
        return of(ctx).getBoolean(KEY_VIDEO_QUALITY_FHD, true);
    }
}
