package com.suboverlay;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Looper;
import android.os.Process;
import java.util.concurrent.atomic.AtomicBoolean;

/** Which app is on screen. Without the permission every app counts as on screen, so the subtitle still works. */
final class Front {
    private static final long INITIAL_LOOKBACK_MS = 24 * 3600 * 1000L;
    private static final long MAIN_THREAD_FALLBACK_WINDOW_MS = 30_000L;

    private final Context context;
    private final UsageStatsManager usage;
    private final AtomicBoolean initialWarmupStarted = new AtomicBoolean(false);
    private volatile boolean initialWarmupDone;
    private long since;
    private volatile String app;

    Front(Context c) {
        context = c;
        usage = c.getSystemService(UsageStatsManager.class);
        since = System.currentTimeMillis() - MAIN_THREAD_FALLBACK_WINDOW_MS;
    }

    boolean is(String wanted) {
        String cur = current();
        if (cur == null) return true;
        return cur.equals(wanted);
    }

    /** Returns the current foreground package name if Usage Stats permission is granted, else null. */
    String current() {
        if (usage == null || !allowed(context)) return null;
        if (!initialWarmupDone && Looper.myLooper() == Looper.getMainLooper()) {
            // Avoid blocking the main thread on a 24-hour UsageEvents scan; warm up once in the background.
            if (initialWarmupStarted.compareAndSet(false, true)) {
                Thread t = new Thread(this::warmUp24h, "front-usage-warmup");
                t.setDaemon(true);
                t.start();
            }
            return queryRecent(MAIN_THREAD_FALLBACK_WINDOW_MS);
        }
        return queryRecent(0L);
    }

    private void warmUp24h() {
        try {
            long now = System.currentTimeMillis();
            String found = scanEvents(now - INITIAL_LOOKBACK_MS, now + 1000);
            synchronized (this) {
                if (app == null && found != null) app = found;
                since = Math.max(since, now - 3000);
                initialWarmupDone = true;
            }
        } catch (Throwable ignored) {
            initialWarmupDone = true;
        }
    }

    private synchronized String queryRecent(long maxWindowMs) {
        long now = System.currentTimeMillis();
        long from = Math.min(since, now);
        if (maxWindowMs > 0 && now - from > maxWindowMs) from = now - maxWindowMs;
        String found = scanEvents(from, now + 1000);
        if (found != null) app = found;
        since = now - 3000;                 // events can be written a moment late; reading some twice does no harm
        return app;
    }

    private String scanEvents(long startMs, long endMs) {
        UsageEvents events = usage.queryEvents(startMs, endMs);
        UsageEvents.Event e = new UsageEvents.Event();
        String latest = null;
        while (events != null && events.getNextEvent(e)) {
            if (e.getEventType() != UsageEvents.Event.MOVE_TO_FOREGROUND) continue;
            latest = e.getPackageName();
        }
        return latest;
    }

    @SuppressWarnings("deprecation")
    static boolean allowed(Context c) {
        AppOpsManager ops = c.getSystemService(AppOpsManager.class);
        return ops != null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }
}
