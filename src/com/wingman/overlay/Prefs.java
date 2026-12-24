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
    /** Free mode: no API key, no AI. Tips come from the screen text and the user's own lists. */
    public static final String FREE_MODE = "free_mode";
    public static final String GOOD_SIGNS = "good_signs";
    public static final String DEALBREAKERS = "dealbreakers";
    public static final String AGE_MIN = "age_min";
    public static final String AGE_MAX = "age_max";

    /** Free mode is on when switched on, or when there's no API key at all. */
    public static boolean isFree(Context c) {
        return get(c).getBoolean(FREE_MODE, false) || str(c, API_KEY).isEmpty();
    }

    public static int intOf(Context c, String key) {
        try { return Integer.parseInt(str(c, key)); } catch (NumberFormatException e) { return 0; }
    }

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

    public static final String[] APPS = {"tinder", "hinge", "breeze"};

    /** tinder / hinge / breeze for a package name, or null for any other app. */
    public static String appFor(String pkg) {
        if (pkg == null) return null;
        if (pkg.startsWith("com.tinder")) return "tinder";
        if (pkg.startsWith("co.hinge")) return "hinge";
        if (pkg.startsWith("social.breeze")) return "breeze";
        return null;
    }

    public static String nameOf(String app) {
        if ("tinder".equals(app)) return "Tinder";
        if ("hinge".equals(app)) return "Hinge";
        if ("breeze".equals(app)) return "Breeze";
        return "the dating app";
    }

    /** Adds time to today's total and, when known, to that app's own count. */
    public static void addUsed(Context c, String app, long ms) {
        SharedPreferences p = get(c);
        boolean fresh = today().equals(p.getString("used_day", ""));
        SharedPreferences.Editor e = p.edit().putString("used_day", today());
        if (!fresh) { for (String a : APPS) e.putLong("used_ms_" + a, 0); e.remove("switch_told"); }
        e.putLong("used_ms", (fresh ? p.getLong("used_ms", 0) : 0) + ms);
        if (app != null) e.putLong("used_ms_" + app, (fresh ? p.getLong("used_ms_" + app, 0) : 0) + ms);
        e.apply();
    }

    /** Milliseconds spent in one dating app today. */
    public static long appUsed(Context c, String app) {
        SharedPreferences p = get(c);
        return today().equals(p.getString("used_day", "")) ? p.getLong("used_ms_" + app, 0) : 0;
    }

    /** Each app's share of the daily limit: the limit split evenly over the three apps. */
    public static long shareMs(Context c) {
        return limitMinutes(c) * 60000L / APPS.length;
    }

    /** Whether the "switch apps" message was already shown today for this app. */
    public static boolean switchTold(Context c, String app) {
        SharedPreferences p = get(c);
        return today().equals(p.getString("used_day", "")) && p.getString("switch_told", "").contains(app);
    }

    public static void setSwitchTold(Context c, String app) {
        SharedPreferences p = get(c);
        p.edit().putString("switch_told", p.getString("switch_told", "") + app + ",").apply();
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
