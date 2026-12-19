package com.wingman.overlay;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.util.Locale;

/**
 * Notices when you tap Like or Pass in Tinder, Hinge or Breeze and saves that as a rating, so
 * Wingman learns your type without extra taps. It only reads; it never taps or swipes anything.
 */
public class SwipeWatcher extends AccessibilityService {
    private static final String[] LIKE = {"like", "heart", "rose", "super like", "superlike", "yes", "vind ik leuk"};
    private static final String[] PASS = {"nope", "pass", "skip", "dislike", "not interested", "no thanks", "remove", "close"};
    private long lastRecord;

    public static boolean isOn(Context c) {
        String list = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        String me = new ComponentName(c, SwipeWatcher.class).flattenToString();
        return list != null && list.toLowerCase(Locale.ROOT).contains(me.toLowerCase(Locale.ROOT));
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        int type = e.getEventType();
        String label = describe(e);
        if (type != AccessibilityEvent.TYPE_VIEW_CLICKED) {
            // Swipes aren't clicks. Look for the LIKE / NOPE stamp the app shows while a card flies away.
            if (label.isEmpty() || label.length() > 40) return;
            if (!(matches(label, LIKE) || matches(label, PASS))) return;
            debug(e.getPackageName() + " [" + AccessibilityEvent.eventTypeToString(type) + "]: " + label);
        } else {
            debug(e.getPackageName() + ": " + (label.isEmpty() ? "(no label)" : label));
        }
        if (label.isEmpty()) return;
        Boolean liked = null;
        if (matches(label, PASS)) liked = false;
        else if (matches(label, LIKE)) liked = true;
        if (liked == null) return;
        long now = System.currentTimeMillis();
        if (now - lastRecord < 1500) return; // one rating per tap
        lastRecord = now;

        String person = OverlayService.recentPerson(); // from the last bubble scan, if fresh
        if (person.isEmpty()) person = screenText();
        if (person.isEmpty()) person = "(profile not scanned)";
        String app = String.valueOf(e.getPackageName());
        TipLog.addSwipe(this, liked, "[" + app + "] " + person);
        OverlayService.onRated();
        Toast.makeText(this, (liked ? "\uD83D\uDC4D" : "\uD83D\uDC4E") + " noted ("
                + TipLog.swipeCount(this) + ")", Toast.LENGTH_SHORT).show();
    }

    private static String describe(AccessibilityEvent e) {
        StringBuilder sb = new StringBuilder();
        if (e.getContentDescription() != null) sb.append(e.getContentDescription()).append(' ');
        for (CharSequence t : e.getText()) sb.append(t).append(' ');
        AccessibilityNodeInfo n = e.getSource();
        if (n != null) {
            if (n.getViewIdResourceName() != null) sb.append(n.getViewIdResourceName().replace('_', ' ')).append(' ');
            if (n.getContentDescription() != null) sb.append(n.getContentDescription()).append(' ');
        }
        return sb.toString().toLowerCase(Locale.ROOT).trim();
    }

    private static boolean matches(String label, String[] words) {
        for (String w : words) {
            if ((" " + label.replace('/', ' ').replace(':', ' ') + " ").contains(" " + w + " ")
                    || label.contains(w + " button") || label.endsWith(w)) return true;
        }
        return false;
    }

    /** The visible text of the profile (name, age, bio), as a fallback description. */
    private String screenText() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "";
        StringBuilder sb = new StringBuilder();
        collect(root, sb, 0);
        String s = sb.toString().replaceAll("\\s+", " ").trim();
        return s.length() > 500 ? s.substring(0, 500) : s;
    }

    private static void collect(AccessibilityNodeInfo n, StringBuilder sb, int depth) {
        if (n == null || depth > 30 || sb.length() > 600) return;
        if (n.getText() != null && n.isVisibleToUser()) sb.append(n.getText()).append(" \u00B7 ");
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), sb, depth + 1);
    }

    @Override public void onInterrupt() {}

    @Override protected void onServiceConnected() {
        Toast.makeText(this, "Wingman automatic mode is on", Toast.LENGTH_SHORT).show();
        debug("service connected");
    }

    /** Keeps the last 40 taps seen in the dating apps, so detection can be tuned. */
    private void debug(String line) {
        android.content.SharedPreferences p = Prefs.get(this);
        String old = p.getString("watch_log", "");
        String stamp = new java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(new java.util.Date());
        String all = stamp + " " + line + "\n" + old;
        String[] lines = all.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(40, lines.length); i++) sb.append(lines[i]).append('\n');
        p.edit().putString("watch_log", sb.toString()).apply();
    }
}
