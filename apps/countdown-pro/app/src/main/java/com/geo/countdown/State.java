package com.geo.countdown;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import java.math.BigInteger;

final class State {
    static SharedPreferences p(Context c) { return c.getSharedPreferences("timer",0); }
    static int boot(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }
    static BigInteger remaining(Context c, TaskStore.Task t) {
        if (t == null) return BigInteger.ZERO;
        if (!"RUNNING".equals(t.status)) return t.remaining;
        int boot=boot(c);
        if (boot>=0 && boot==t.boot)
            return SecondsMath.remaining(t.endElapsed, SystemClock.elapsedRealtime());
        return SecondsMath.remaining(t.endWall, System.currentTimeMillis());
    }
    static String format(BigInteger ms) { return SecondsMath.seconds(ms).toString(); }
}
