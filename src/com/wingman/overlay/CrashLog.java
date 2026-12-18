package com.wingman.overlay;

import android.content.Context;

import java.io.PrintWriter;
import java.io.StringWriter;

/** Saves the last crash so the app can show it (and the user can share it) next time it opens. */
public final class CrashLog {
    private CrashLog() {}

    public static void install(final Context ctx) {
        final Context app = ctx.getApplicationContext();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        if (prev instanceof Handler) return;
        Thread.setDefaultUncaughtExceptionHandler(new Handler(app, prev));
    }

    public static void save(Context c, String where, Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        String s = sw.toString();
        if (s.length() > 3000) s = s.substring(0, 3000);
        Prefs.get(c).edit().putString("last_crash", "Android " + android.os.Build.VERSION.RELEASE + " ("
                + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + ")\n" + where + ": " + s).commit();
    }

    public static String take(Context c) {
        String s = Prefs.get(c).getString("last_crash", "");
        Prefs.get(c).edit().remove("last_crash").apply();
        return s;
    }

    private static final class Handler implements Thread.UncaughtExceptionHandler {
        private final Context app;
        private final Thread.UncaughtExceptionHandler prev;
        Handler(Context app, Thread.UncaughtExceptionHandler prev) { this.app = app; this.prev = prev; }
        @Override public void uncaughtException(Thread t, Throwable e) {
            try { save(app, "Crash", e); } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(t, e);
        }
    }
}
