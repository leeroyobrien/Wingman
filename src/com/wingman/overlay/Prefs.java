package com.wingman.overlay;

import android.content.Context;
import android.content.SharedPreferences;

/** Simple wrapper around the app's private settings. */
public final class Prefs {
    public static final String API_KEY = "api_key";
    public static final String MY_TYPE = "my_type";
    public static final String ABOUT_ME = "about_me";
    public static final String LANGUAGE = "language";
    public static final String LIMIT_MIN = "limit_min";
    /** Message suggestions on Tinder (off unless turned on). Hinge always gets them, Breeze never. */
    public static final String TINDER_MSGS = "tinder_msgs";
    public static final int DEFAULT_LIMIT_MIN = 45;

    private Prefs() {}

    public static SharedPreferences get(Context c) {
        return c.getSharedPreferences("wingman", Context.MODE_PRIVATE);
    }

    public static final String DEFAULT_TYPE = "";

    public static final String DEFAULT_ABOUT = "";

    /** Built-in starting value for a setting the user hasn't saved yet. */
    public static String defaultFor(String key) {
        if (MY_TYPE.equals(key)) return DEFAULT_TYPE;
        if (ABOUT_ME.equals(key)) return DEFAULT_ABOUT;
        return "";
    }

    /** Daily limit in minutes; 0 means no limit. */
    public static int limitMinutes(Context c) {
        String v = get(c).getString(LIMIT_MIN, "").trim();
        if (v.isEmpty()) return DEFAULT_LIMIT_MIN;
        try { return Math.max(0, Integer.parseInt(v)); } catch (NumberFormatException e) { return DEFAULT_LIMIT_MIN; }
    }

    private static String today() {
        return new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
    }

    /** Milliseconds the bubble has been on (with the screen on) today. */
    public static long usedToday(Context c) {
        SharedPreferences p = get(c);
        return today().equals(p.getString("used_day", "")) ? p.getLong("used_ms", 0) : 0;
    }

    public static void addUsed(Context c, long ms) {
        get(c).edit().putString("used_day", today()).putLong("used_ms", usedToday(c) + ms).apply();
    }

    public static boolean limitReached(Context c) {
        int lim = limitMinutes(c);
        return lim > 0 && usedToday(c) >= lim * 60000L;
    }

    public static String str(Context c, String key) {
        String v = get(c).getString(key, "").trim();
        return v.isEmpty() ? defaultFor(key) : v; // empty field falls back to the built-in text
    }
}
