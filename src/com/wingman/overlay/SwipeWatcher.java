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
    private static final String[] LIKE = {"like", "heart", "rose", "super like", "superlike", "vind ik leuk"};
    private static final String[] PASS = {"nope", "pass", "skip", "dislike", "not interested"};
    private long lastRecord;
    static SwipeWatcher instance;
    static volatile String lastPkg;
    static volatile long lastPkgAt;

    /** The dating app on screen right now (tinder / hinge / breeze), or null if it's another app. */
    static String currentApp() {
        SwipeWatcher w = instance;
        if (w == null) return null;
        try {
            AccessibilityNodeInfo root = w.getRootInActiveWindow();
            if (root != null && root.getPackageName() != null) {
                String pkg = root.getPackageName().toString();
                if (!pkg.equals(w.getPackageName())) return Prefs.appFor(pkg);
            }
        } catch (Exception ignored) {}
        // No window info: use the app we last saw events from, if that was recent.
        return System.currentTimeMillis() - lastPkgAt < 90000 ? Prefs.appFor(lastPkg) : null;
    }

    public static boolean isOn(Context c) {
        String list = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        String me = new ComponentName(c, SwipeWatcher.class).flattenToString();
        return list != null && list.toLowerCase(Locale.ROOT).contains(me.toLowerCase(Locale.ROOT));
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        int type = e.getEventType();
        if (e.getPackageName() != null) { lastPkg = e.getPackageName().toString(); lastPkgAt = System.currentTimeMillis(); }
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) { OverlayService.onScrolled(); return; }
        if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            checkChat();
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        }
        final String label = describe(e);
        final String app = String.valueOf(e.getPackageName());
        boolean click = type == AccessibilityEvent.TYPE_VIEW_CLICKED;
        if (app.startsWith("co.hinge")) { hinge(e, click, label, app); return; }
        if (!click) {
            // Swipes aren't clicks. Only a short LIKE / NOPE stamp on the card counts; the button bar
            // ("gamepad") redraws both buttons during a swipe, so it says nothing about the direction.
            if (label.isEmpty() || label.length() > 40 || label.contains("gamepad")) return;
            if (!(matches(label, LIKE) || matches(label, PASS))) return;
            debug(app + " [" + AccessibilityEvent.eventTypeToString(type) + "]: " + label);
        } else {
            debug(app + ": " + (label.isEmpty() ? "(no label)" : label));
        }
        final Boolean liked = verdict(label);
        if (liked == null) return;
        long now = System.currentTimeMillis();
        if (click) {
            // A tap is certain: it wins over any swipe guess still waiting.
            handler.removeCallbacksAndMessages(null);
            if (now - lastRecord < 1500 && lastWasClick) return;
            record(liked, app, true);
        } else {
            if (now - lastRecord < 1500) return;
            handler.removeCallbacksAndMessages(null);
            handler.postDelayed(new Runnable() { @Override public void run() { record(liked, app, false); } }, 700);
        }
    }

    private boolean inChat;
    private long lastChatCheck;

    /** A chat has a message box; profiles don't. Noticing the box appear opens the message pop-up. */
    private void checkChat() {
        long now = System.currentTimeMillis();
        if (now - lastChatCheck < 1500) return;
        lastChatCheck = now;
        AccessibilityNodeInfo root;
        try { root = getRootInActiveWindow(); } catch (Exception e) { return; }
        if (root == null || Prefs.appFor(String.valueOf(root.getPackageName())) == null) { inChat = false; return; }
        boolean chat = hasEditable(root, 0);
        if (chat && !inChat) { debug("chat opened"); OverlayService.onChatOpened(); }
        inChat = chat;
    }

    private static boolean hasEditable(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 25) return false;
        if (n.isEditable() && n.isVisibleToUser()) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (hasEditable(n.getChild(i), depth + 1)) return true;
        return false;
    }

    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean lastWasClick;

    /** true = like, false = pass, null = neither. Likes are checked first: "dislike" is in PASS on its own. */
    /**
     * Hinge has no swiping. Every photo and prompt has its own heart, and tapping one only opens the
     * "Send like" sheet, so a like only counts once "Send like" is tapped. Not interested is the X in
     * the bottom-left corner.
     */
    private void hinge(AccessibilityEvent e, boolean click, String label, String app) {
        if (!click) return; // the hearts redraw all the time; only taps mean anything here
        boolean bottomLeft = false;
        try {
            AccessibilityNodeInfo src = e.getSource();
            if (src != null) {
                android.graphics.Rect r = new android.graphics.Rect();
                src.getBoundsInScreen(r);
                android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
                bottomLeft = r.centerX() < dm.widthPixels * 0.3 && r.centerY() > dm.heightPixels * 0.7
                        && r.width() < dm.widthPixels * 0.3;
            }
        } catch (Exception ignored) {}
        debug(app + ": " + (label.isEmpty() ? "(no label)" : label) + (bottomLeft ? " [bottom-left]" : ""));
        Boolean liked = null;
        if (label.contains("send") && (label.contains("like") || label.contains("rose"))) liked = true;
        else if (matches(label, PASS) || label.contains("remove") || label.contains("not for me")) liked = false;
        else if (bottomLeft && !label.contains("send") && !label.contains("like") && !label.contains("comment")) liked = false;
        if (liked == null) return;
        long now = System.currentTimeMillis();
        if (now - lastRecord < 1500) return;
        record(liked, app, true);
    }

    private static Boolean verdict(String label) {
        if (label.contains("dislike")) return false;
        boolean like = matches(label, LIKE), pass = matches(label, PASS);
        if (like && !pass) return true;
        if (pass && !like) return false;
        return null; // both or neither: too unsure to guess
    }

    private void record(boolean liked, String app, boolean fromClick) {
        lastRecord = System.currentTimeMillis();
        lastWasClick = fromClick;
        String person = OverlayService.recentPerson(); // from the last bubble scan, if fresh
        if (person.isEmpty()) person = screenText();
        if (person.isEmpty()) person = "(profile not scanned)";
        TipLog.addSwipe(this, liked, "[" + app + "] " + person);
        debug("=> saved as " + (liked ? "LIKE" : "PASS") + (fromClick ? " (tap)" : " (swipe)"));
        OverlayService.onRated();
        Toast.makeText(this, (liked ? "\uD83D\uDC4D like" : "\uD83D\uDC4E pass") + " noted ("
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

    /**
     * All the text the phone can read in the open dating app (for free mode). With a box, only text
     * inside that part of the screen.
     */
    static String readText(android.graphics.RectF box) {
        SwipeWatcher w = instance;
        if (w == null) return "";
        AccessibilityNodeInfo root;
        try { root = w.getRootInActiveWindow(); } catch (Exception e) { return ""; }
        if (root == null) return "";
        StringBuilder sb = new StringBuilder();
        readAll(root, sb, 0, box);
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private static void readAll(AccessibilityNodeInfo n, StringBuilder sb, int depth, android.graphics.RectF box) {
        if (n == null || depth > 40 || sb.length() > 4000) return;
        if (n.isEditable()) return; // that's the user's own draft, not the profile
        CharSequence t = n.getText() != null ? n.getText() : n.getContentDescription();
        if (t != null && t.length() > 1) {
            boolean in = true;
            if (box != null) {
                android.graphics.Rect r = new android.graphics.Rect();
                n.getBoundsInScreen(r);
                in = n.isVisibleToUser() && android.graphics.RectF.intersects(box, new android.graphics.RectF(r));
            }
            if (in) sb.append(t).append(" \u00B7 ");
        }
        for (int i = 0; i < n.getChildCount(); i++) readAll(n.getChild(i), sb, depth + 1, box);
    }

    /** True when the open screen has a message box, which means it's a chat. */
    static boolean chatOpen() {
        SwipeWatcher w = instance;
        if (w == null) return false;
        try { return hasEditable(w.getRootInActiveWindow(), 0); } catch (Exception e) { return false; }
    }

    /** What the user has typed in the message box so far (not the grey hint), or "". */
    static String draft() {
        SwipeWatcher w = instance;
        if (w == null) return "";
        try {
            AccessibilityNodeInfo e = findEditable(w.getRootInActiveWindow(), 0);
            if (e == null || e.getText() == null) return "";
            if (e.isShowingHintText()) return "";
            CharSequence hint = e.getHintText();
            String t = e.getText().toString();
            return hint != null && t.equals(hint.toString()) ? "" : t;
        } catch (Exception ex) { return ""; }
    }

    private static AccessibilityNodeInfo findEditable(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 25) return null;
        if (n.isEditable() && n.isVisibleToUser()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo f = findEditable(n.getChild(i), depth + 1);
            if (f != null) return f;
        }
        return null;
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

    @Override public void onDestroy() { if (instance == this) instance = null; super.onDestroy(); }

    @Override protected void onServiceConnected() {
        instance = this;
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
