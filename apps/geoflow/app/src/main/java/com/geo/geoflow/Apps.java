package com.geo.geoflow;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import java.text.Collator;
import java.util.ArrayList;

final class Apps {
    static Intent launcher() {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    }
    static ArrayList<Routine.Step> choices(Context c) {
        PackageManager pm = c.getPackageManager();
        ArrayList<Routine.Step> list = new ArrayList<>();
        for (ResolveInfo info:pm.queryIntentActivities(launcher(),0)) {
            if (info.activityInfo == null || !info.activityInfo.exported || !info.activityInfo.enabled) continue;
            String pkg = info.activityInfo.packageName;
            if (pkg.equals(c.getPackageName())) continue;
            CharSequence title = info.loadLabel(pm);
            String name = title == null ? pkg : title.toString().trim().replace('\n',' ');
            if(name.isEmpty() || name.length()>256 || !Routine.clean(name))name=pkg;
            list.add(Routine.Step.open(pkg,info.activityInfo.name,name));
        }
        Collator sort = Collator.getInstance();
        list.sort((a,b) -> sort.compare(a.label,b.label));
        list.add(0,Routine.Step.open(Routine.PRACTICE,"","Practice"));
        return list;
    }
    static String expected(Context c, Routine.Step s) {
        return Routine.PRACTICE.equals(s.pkg) ? c.getPackageName() : s.pkg;
    }
    static Intent launchIntent(Context c, Routine.Step s) {
        if (Routine.PRACTICE.equals(s.pkg))
            return new Intent(c,PracticeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (s.pkg.equals(c.getPackageName())) return null;
        Intent main = launcher().setPackage(s.pkg);
        for (ResolveInfo info:c.getPackageManager().queryIntentActivities(main,0)) {
            if (info.activityInfo == null || !info.activityInfo.exported || !info.activityInfo.enabled) continue;
            if (!s.activity.isEmpty() && !info.activityInfo.name.equals(s.activity)) continue;
            return main.setComponent(new ComponentName(s.pkg,info.activityInfo.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        }
        return null;
    }
}
