package com.suboverlay;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Process;

/** Which app is on screen. Without the permission every app counts as on screen, so the subtitle still works. */
final class Front {
    private final Context context;
    private final UsageStatsManager usage;
    private long since = System.currentTimeMillis() - 24 * 3600 * 1000L;
    private String app;

    Front(Context c) { context = c; usage = c.getSystemService(UsageStatsManager.class); }

    boolean is(String wanted) {
        if (usage == null) return true;
        long now = System.currentTimeMillis();
        UsageEvents events = usage.queryEvents(Math.min(since, now), now + 1000);
        UsageEvents.Event e = new UsageEvents.Event();
        while (events != null && events.getNextEvent(e)) {
            if (e.getEventType() != UsageEvents.Event.MOVE_TO_FOREGROUND) continue;
            app = e.getPackageName();
        }
        since = now - 3000;                 // events can be written a moment late; reading some twice does no harm
        return app == null || app.equals(wanted) || !allowed(context);
    }

    @SuppressWarnings("deprecation")
    static boolean allowed(Context c) {
        AppOpsManager ops = c.getSystemService(AppOpsManager.class);
        return ops != null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }
}
