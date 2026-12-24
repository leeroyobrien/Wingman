package com.wingman.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.ByteBuffer;

/** Shows the floating paperclip, grabs the screen on tap, and shows Claude's tips in a pop-up. */
public class OverlayService extends Service {
    public static final String ACTION_START = "start";
    public static final String ACTION_STOP = "stop";
    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_DATA = "data";
    private static final String CHANNEL = "wingman";
    /** True while the bubble is up, so the main screen can launch dating apps straight away. */
    public static volatile boolean running;
    private static volatile String lastPerson = "";
    private static volatile long lastPersonAt;
    private static volatile OverlayService instance;

    /** Description of the profile scanned in the last 10 minutes, or "". */
    public static String recentPerson() {
        return System.currentTimeMillis() - lastPersonAt < 600000L ? lastPerson : "";
    }

    private static volatile String profileNotes = "";
    private static volatile boolean profileIncomplete;

    /** You scrolled in the dating app: if this profile isn't fully seen yet, look again once you stop. */
    public static void onScrolled() {
        final OverlayService s = instance;
        if (s == null) return;
        boolean freeRefresh = Prefs.isFree(s) && s.popup != null && s.lastWasProfile;
        if (!profileIncomplete && !freeRefresh) return;
        s.main.removeCallbacks(s.autoRescan);
        s.main.postDelayed(s.autoRescan, 1500);
    }

    private final Runnable autoRescan = new Runnable() { @Override public void run() {
        if (busy || aimView != null || Prefs.limitReached(OverlayService.this)) return;
        if (!profileIncomplete && !(Prefs.isFree(OverlayService.this) && popup != null && lastWasProfile)) return;
        removePopup();
        onBubbleTap();
    } };

    /** Called when a chat (a screen with a message box) opens in a dating app: show message ideas. */
    public static void onChatOpened() {
        final OverlayService s = instance;
        if (s == null) return;
        s.main.removeCallbacks(s.chatScan);
        s.main.postDelayed(s.chatScan, 1200);
    }

    private final Runnable chatScan = new Runnable() { @Override public void run() {
        if (busy || aimView != null || Prefs.limitReached(OverlayService.this)) return;
        profileIncomplete = false;
        removePopup();
        onBubbleTap();
    } };

    /** Called when a like/pass was detected: that profile's tips are done. */
    public static void onRated() {
        lastPerson = "";
        profileNotes = "";
        profileIncomplete = false;
        final OverlayService s = instance;
        if (s != null) s.main.post(new Runnable() { @Override public void run() {
            s.removePopup();
            // the next profile is loading: check it automatically, no tap needed
            s.main.postDelayed(new Runnable() { @Override public void run() {
                if (instance == s && !s.busy && s.popup == null && !Prefs.limitReached(s)) s.onBubbleTap();
            } }, 1800);
        } });
    }

    private WindowManager wm;
    private Handler main;
    private HandlerThread bgThread;
    private Handler bg;

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private Image latest; // only touched on bg thread
    private int capW, capH, scrW, scrH;
    private boolean focusMode; // true while the next answer is for a box the user drew
    private final Runnable longPress = new Runnable() { @Override public void run() { startAim(); } };
    private boolean longPressed;

    private TextView bubble;
    private WindowManager.LayoutParams bubbleLp;
    private View popup, minimized;
    private WindowManager.LayoutParams popupLp;
    private GradientDrawable bubbleRing;
    private boolean busy;
    private boolean warned;
    private long lastTick;
    private static final long TICK_MS = 30000;
    private final Runnable ticker = new Runnable() { @Override public void run() { tick(); } };

    private interface BitmapCallback { void onBitmap(Bitmap b); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        main = new Handler(Looper.getMainLooper());
        bgThread = new HandlerThread("wingman-capture");
        bgThread.start();
        bg = new Handler(bgThread.getLooper());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            return doStart(intent);
        } catch (Throwable t) {
            CrashLog.save(this, "Starting the bubble failed", t);
            toast("Wingman couldn't start: " + t.getClass().getSimpleName() + ". Open Wingman to see details.");
            stopSelf();
            return START_NOT_STICKY;
        }
    }

    private int doStart(Intent intent) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startInForeground();
        if (projection == null) {
            int code = intent.getIntExtra(EXTRA_CODE, 0);
            Intent data = intent.getParcelableExtra(EXTRA_DATA);
            if (data == null) { stopSelf(); return START_NOT_STICKY; }
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = mpm.getMediaProjection(code, data);
            if (projection == null) { stopSelf(); return START_NOT_STICKY; }
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { main.post(new Runnable() { @Override public void run() { stopSelf(); } }); }
            }, main);
            startCapture();
        }
        running = true;
        if (bubble == null) { addBubble(); toast("Wingman is on. Tap the paperclip for tips, or hold it to point at something to reply to"); }
        lastTick = System.currentTimeMillis();
        main.removeCallbacks(ticker);
        main.postDelayed(ticker, TICK_MS);
        if (Prefs.limitReached(this)) timeUp();
        return START_NOT_STICKY;
    }

    private void startInForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Wingman bubble", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("Wingman is on")
                .setContentText("Tap the paperclip on your dating app for tips")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build())
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(1, n);
        }
    }

    // ---------- daily time limit ----------

    private void tick() {
        long now = System.currentTimeMillis();
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        String app = null;
        if (pm.isInteractive()) {
            long ms = Math.min(now - lastTick, TICK_MS * 2);
            if (SwipeWatcher.instance != null) {
                // Automatic mode knows which app is open: only dating-app time counts.
                app = SwipeWatcher.currentApp();
                if (app != null) Prefs.addUsed(this, app, ms);
            } else {
                // Without it, count the time towards the last dating app Wingman saw or opened.
                app = Prefs.get(this).getString("last_app", null);
                if (!isDating(app)) app = null;
                Prefs.addUsed(this, app, ms);
            }
        }
        lastTick = now;
        int lim = Prefs.limitMinutes(this);
        long left = lim * 60000L - Prefs.usedToday(this);
        if (lim > 0 && left <= 0) { timeUp(); return; }
        if (lim > 0 && isDating(app) && !busy && left > 5 * 60000L
                && Prefs.appUsed(this, app) >= Prefs.shareMs(this) && !Prefs.switchTold(this, app)) {
            Prefs.setSwitchTold(this, app);
            showSwitch(app, lim);
        }
        if (lim > 0 && !warned && left <= 5 * 60000L && !busy) {
            warned = true;
            showMessage("\u23F0 About 5 minutes left for today. Time to wrap up your chats.");
        }
        main.postDelayed(ticker, TICK_MS);
    }

    /**
     * Which dating app is open: asked from the phone in automatic mode, otherwise the app you opened
     * through Wingman (or last seen). Null when it can't tell.
     */
    static String knownApp(Context c) {
        if (SwipeWatcher.instance != null) {
            String a = SwipeWatcher.currentApp();
            if (a != null) return a;
        }
        String last = Prefs.get(c).getString("last_app", null);
        return isDating(last) ? last : null;
    }

    private static boolean isDating(String app) {
        return "tinder".equals(app) || "hinge".equals(app) || "breeze".equals(app);
    }

    /** This app used up its share of today's time: suggest one of the others. */
    private void showSwitch(String app, int lim) {
        StringBuilder others = new StringBuilder();
        for (String a : Prefs.APPS) {
            if (a.equals(app) || Prefs.appUsed(this, a) >= Prefs.shareMs(this)) continue;
            if (others.length() > 0) others.append(" or ");
            others.append(Prefs.nameOf(a));
        }
        long share = Prefs.shareMs(this) / 60000L;
        String msg = "\uD83D\uDD04 That's your " + share + " minutes on " + Prefs.nameOf(app) + " for today. ";
        msg += others.length() > 0 ? "Switch to " + others + " now." : "Take a break, or use the minutes you have left wisely.";
        showMessage(msg);
    }

    private void timeUp() {
        main.removeCallbacks(ticker);
        LinearLayout card = newCard("Wingman");
        card.addView(line("\u270B That's enough for today!", Theme.FIB[0], true));
        card.addView(line("You've been on the dating apps for " + Prefs.limitMinutes(this) + " minutes. "
                + "Wait until tomorrow; nobody falls for someone who's online all day anyway.", Theme.TEXT, false));
        card.addView(line("Switch apps and do something else: bake something, play a game, read a chapter, "
                + "or text a friend.", Theme.TEXT, false));
        TextView go = line("\uD83C\uDFE0 Close the dating app", Theme.FIB[5], true);
        go.setPadding(0, dp(12), 0, dp(4));
        go.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
            stopSelf();
        } });
        card.addView(go);
        showCard(card);
        if (bubble != null) bubble.setVisibility(View.GONE);
        // Stop on our own after a minute even if they don't tap anything.
        main.postDelayed(new Runnable() { @Override public void run() { stopSelf(); } }, 60000);
    }

    // ---------- screen capture ----------

    private void startCapture() {
        DisplayMetrics dm = new DisplayMetrics();
        DisplayManager dmgr = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        dmgr.getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealMetrics(dm);
        int w = dm.widthPixels, h = dm.heightPixels;
        scrW = w; scrH = h;
        int dpi = getResources().getDisplayMetrics().densityDpi;
        float scale = Math.min(1f, 720f / Math.min(w, h)); // keep uploads small and fast
        capW = Math.round(w * scale) & ~1;
        capH = Math.round(h * scale) & ~1;

        reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 3);
        reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() { @Override public void onImageAvailable(ImageReader r) {
            Image img = null;
            try { img = r.acquireLatestImage(); } catch (Exception ignored) {}
            if (img != null) {
                if (latest != null) latest.close();
                latest = img;
            }
        } }, bg);
        display = projection.createVirtualDisplay("wingman", capW, capH, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, bg);
    }

    /** Hides our own views, waits for a fresh frame, then hands back a bitmap on the main thread. */
    private void grab(final BitmapCallback done) {
        bg.postDelayed(new Runnable() { @Override public void run() {
            Bitmap bmp = null;
            if (latest != null) {
                try { bmp = toBitmap(latest); } catch (Exception ignored) {}
            }
            final Bitmap result = bmp;
            main.post(new Runnable() { @Override public void run() { done.onBitmap(result); } });
        } }, 450);
    }

    private Bitmap toBitmap(Image img) {
        Image.Plane p = img.getPlanes()[0];
        ByteBuffer buf = p.getBuffer();
        buf.rewind();
        int pixelStride = p.getPixelStride();
        int rowStride = p.getRowStride();
        int w = img.getWidth(), h = img.getHeight();
        int padded = rowStride / pixelStride;
        Bitmap b = Bitmap.createBitmap(padded, h, Bitmap.Config.ARGB_8888);
        b.copyPixelsFromBuffer(buf);
        return padded == w ? b : Bitmap.createBitmap(b, 0, 0, w, h);
    }

    private static boolean looksBlack(Bitmap b) {
        int dark = 0, total = 0;
        for (int y = 0; y < b.getHeight(); y += Math.max(1, b.getHeight() / 40)) {
            for (int x = 0; x < b.getWidth(); x += Math.max(1, b.getWidth() / 20)) {
                int c = b.getPixel(x, y);
                total++;
                if (Color.red(c) + Color.green(c) + Color.blue(c) < 30) dark++;
            }
        }
        return total > 0 && dark > total * 0.97;
    }

    // ---------- bubble ----------

    private int overlayType() {
        return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
    }

    private void addBubble() {
        bubble = new TextView(this);
        bubble.setText("");
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        bubble.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Theme.BG);
        bg.setStroke(dp(2), Theme.FIB[0]);
        bubbleRing = bg;
        android.graphics.drawable.Drawable face = getResources().getDrawable(R.drawable.mascot, null);
        android.graphics.drawable.LayerDrawable layers =
                new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{bg, face});
        layers.setLayerInset(1, dp(4), dp(4), dp(4), dp(4));
        bubble.setBackground(layers);
        bubble.setElevation(dp(6));

        int size = dp(56);
        bubbleLp = new WindowManager.LayoutParams(size, size, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        bubbleLp.x = getResources().getDisplayMetrics().widthPixels - size - dp(8);
        bubbleLp.y = getResources().getDisplayMetrics().heightPixels / 3;

        bubble.setOnTouchListener(new View.OnTouchListener() {
            int startX, startY; float downX, downY; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = bubbleLp.x; startY = bubbleLp.y;
                        downX = e.getRawX(); downY = e.getRawY(); moved = false; longPressed = false;
                        main.postDelayed(longPress, 550);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - downX), dy = (int) (e.getRawY() - downY);
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) { moved = true; main.removeCallbacks(longPress); }
                        if (moved) {
                            bubbleLp.x = startX + dx; bubbleLp.y = startY + dy;
                            wm.updateViewLayout(bubble, bubbleLp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        main.removeCallbacks(longPress);
                        if (!moved && !longPressed) onBubbleTap();
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, bubbleLp);
    }

    // ---------- aim: draw a box around what you want to react to ----------

    private View aimView;

    /** A clear button to point at one thing (a photo, a prompt, a message) and get messages about it. */
    private TextView aimPill() {
        TextView p = new TextView(this);
        p.setText("\uD83C\uDFAF  Point at something to reply to");
        p.setTextColor(Theme.onColor(Theme.FIB[0]));
        p.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setGravity(Gravity.CENTER);
        p.setPadding(dp(12), dp(10), dp(12), dp(10));
        p.setBackground(Theme.round(Theme.FIB[0], dp(20), 0, 0));
        p.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startAim(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), dp(6), dp(4));
        p.setLayoutParams(lp);
        return p;
    }

    private void startAim() {
        longPressed = true;
        if (busy || Prefs.limitReached(this)) return;
        removePopup();
        final AimView v = new AimView(this);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        aimView = v;
        wm.addView(v, lp);
    }

    private void endAim(final android.graphics.RectF box) {
        if (aimView != null) { try { wm.removeView(aimView); } catch (Exception ignored) {} aimView = null; }
        if (box == null || box.width() < dp(24) || box.height() < dp(24)) return; // just a tap: cancel
        focusBox = box;
        main.postDelayed(new Runnable() { @Override public void run() { onBubbleTap(); } }, 150);
    }

    private android.graphics.RectF focusBox;

    /** Full-screen see-through layer where you drag a rectangle. */
    private class AimView extends View {
        private final android.graphics.Paint stroke = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint shade = new android.graphics.Paint();
        private float x0, y0, x1, y1;
        private boolean drawing;

        AimView(android.content.Context c) {
            super(c);
            stroke.setStyle(android.graphics.Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(3));
            stroke.setColor(Theme.FIB[0]);
            shade.setColor(0x77000000);
            text.setColor(Color.WHITE);
            text.setTextSize(dp(20));
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextAlign(android.graphics.Paint.Align.CENTER);
            small.setColor(0xCCFFFFFF);
            small.setTextSize(dp(15));
            small.setTextAlign(android.graphics.Paint.Align.CENTER);
            banner.setColor(Theme.FIB[0]);
            fill.setColor(0x33FFFFFF);
        }

        private final android.graphics.Paint text = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint small = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint banner = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint fill = new android.graphics.Paint();

        @Override protected void onDraw(android.graphics.Canvas c) {
            c.drawRect(0, 0, getWidth(), getHeight(), shade);
            float cx = getWidth() / 2f;
            if (drawing) {
                android.graphics.RectF r = new android.graphics.RectF(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1));
                c.drawRect(r, fill);
                c.drawRect(r, stroke);
                return;
            }
            // Instructions, shown until you start drawing.
            float top = dp(90);
            c.drawRoundRect(new android.graphics.RectF(dp(16), top, getWidth() - dp(16), top + dp(150)), dp(20), dp(20), banner);
            c.drawText("\uD83C\uDFAF What do you want to reply to?", cx, top + dp(42), text);
            c.drawText("Drag your finger over it to draw a box:", cx, top + dp(78), small);
            c.drawText("a photo, a prompt or a message.", cx, top + dp(102), small);
            c.drawText("Tap without dragging to cancel.", cx, top + dp(132), small);
            // A small example box so it's clear what "draw a box" means.
            float bw = dp(140), bh = dp(90), by = getHeight() / 2f - bh / 2f;
            android.graphics.Paint dash = new android.graphics.Paint(stroke);
            dash.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(10), dp(8)}, 0));
            c.drawRect(cx - bw / 2f, by, cx + bw / 2f, by + bh, dash);
            c.drawText("like this", cx, by + bh + dp(26), small);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: x0 = x1 = e.getRawX(); y0 = y1 = e.getRawY(); drawing = true; invalidate(); return true;
                case MotionEvent.ACTION_MOVE: x1 = e.getRawX(); y1 = e.getRawY(); invalidate(); return true;
                case MotionEvent.ACTION_UP:
                    endAim(new android.graphics.RectF(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1)));
                    return true;
            }
            return false;
        }
    }

    /** Draws the user's box onto the screenshot so Claude sees what they pointed at. */
    private Bitmap markBox(Bitmap shot, android.graphics.RectF box) {
        Bitmap b = shot.copy(Bitmap.Config.ARGB_8888, true);
        float sx = (float) b.getWidth() / scrW, sy = (float) b.getHeight() / scrH;
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setStyle(android.graphics.Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(3, b.getWidth() / 120f));
        p.setColor(Color.RED);
        new android.graphics.Canvas(b).drawRect(box.left * sx, box.top * sy, box.right * sx, box.bottom * sy, p);
        return b;
    }

    private void onBubbleTap() {
        if (Prefs.limitReached(this)) { timeUp(); return; }
        if (busy) { toast("Still thinking..."); return; }
        final android.graphics.RectF box = focusBox;
        focusBox = null;
        if (box == null) {
            if (popup != null) { minimizePopup(); return; } // tap while open: tuck the tips away
            if (minimized != null) { restorePopup(); return; } // tap while tucked away: bring them back
        }
        busy = true;
        bubble.setVisibility(View.INVISIBLE);
        grab(new BitmapCallback() { @Override public void onBitmap(final Bitmap bmp) {
            bubble.setVisibility(View.VISIBLE);
            if (Prefs.isFree(OverlayService.this)) { busy = false; freeScan(bmp, box); return; }
            if (bmp == null) {
                busy = false;
                showMessage("I couldn't see the screen. Stop and start the bubble again from the Wingman app.");
                return;
            }
            if (looksBlack(bmp)) {
                busy = false;
                showMessage("This screen is blocked for screenshots by the app, so I only see black. "
                        + "Try the chat list or a different screen.");
                return;
            }
            bubble.setAlpha(0.45f); // dimmed while thinking
            showMessage(box != null ? "Even kijken wat ik daarop kan zeggen..." : "Hmm, let me have a look...");
            final Bitmap toSend = box != null ? markBox(bmp, box) : bmp;
            new Thread(new Runnable() { @Override public void run() {
                JSONObject res = null; String err = null;
                try { res = ClaudeClient.analyze(OverlayService.this, toSend, box != null, profileNotes); } catch (Exception e) { err = e.getMessage(); }
                final JSONObject fres = res; final String ferr = err;
                main.post(new Runnable() { @Override public void run() {
                    busy = false;
                    if (bubble != null) bubble.setAlpha(1f);
                    if (fres != null) {
                        if ("profile".equals(fres.optString("screen"))) {
                            lastPerson = fres.optString("person_summary");
                            lastPersonAt = System.currentTimeMillis();
                            profileNotes = lastPerson; // merged by Claude when it's the same person
                            profileIncomplete = !fres.optBoolean("profile_complete");
                        } else {
                            profileNotes = "";
                            profileIncomplete = false;
                        }
                        focusMode = box != null;
                        showTips(fres); logTips(fres);
                        focusMode = false;
                    }
                    else showMessage("Oops: " + ferr);
                } });
            } }).start();
        } });
    }

    // ---------- free mode ----------

    private Bitmap lastShot;
    private String askApp;
    private boolean askChat, askFocus, lastWasProfile;

    /** Free mode: read the screen text on the phone and answer from the lists and the opener bank. */
    private void freeScan(Bitmap bmp, android.graphics.RectF box) {
        String app = knownApp(this);
        boolean chat = SwipeWatcher.chatOpen();
        lastShot = bmp == null ? null : (box != null ? markBox(bmp, box) : bmp);
        askApp = app; askChat = chat; askFocus = box != null;
        if (SwipeWatcher.instance == null) {
            LinearLayout card = newCard("Wingman (free)");
            card.addView(line("Free mode reads the profile through automatic mode, which is off. "
                    + "Turn it on from the Wingman home screen. Until then, ask Claude:", Theme.TEXT, false));
            card.addView(pillRow(false));
            showCard(card);
            return;
        }
        String text = SwipeWatcher.readText(box);
        if (!chat && box == null) {
            // Same profile, scrolled further: add the new text to what was already read.
            if (lastWasProfile && System.currentTimeMillis() - lastPersonAt < 180000 && !profileNotes.isEmpty()) {
                text = merge(profileNotes, text);
            }
            profileNotes = text;
            lastPerson = text.length() > 400 ? text.substring(0, 400) : text;
            lastPersonAt = System.currentTimeMillis();
        }
        lastWasProfile = !chat && box == null;
        profileIncomplete = false;
        JSONObject r = FreeCoach.analyze(this, text, app, chat, chat ? SwipeWatcher.draft() : "", box != null);
        focusMode = box != null;
        showTips(r); logTips(r);
        focusMode = false;
    }

    private static String merge(String a, String b) {
        java.util.LinkedHashSet<String> parts = new java.util.LinkedHashSet<String>();
        for (String p : (a + " \u00B7 " + b).split(" \u00B7 ")) if (!p.trim().isEmpty()) parts.add(p.trim());
        StringBuilder sb = new StringBuilder();
        for (String p : parts) { if (sb.length() > 0) sb.append(" \u00B7 "); sb.append(p); }
        String out = sb.toString();
        return out.length() > 6000 ? out.substring(0, 6000) : out;
    }

    /**
     * Sends the screenshot and a ready-made question to the free Claude app. The question is also
     * copied, in case the app doesn't fill it in. The user sends it themselves.
     */
    private void askClaude() {
        String q = FreeCoach.question(this, askApp, askChat, askFocus);
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("wingman", q));
        android.net.Uri uri = (lastShot != null && !looksBlack(lastShot)) ? saveShot(lastShot) : null;
        Intent send = new Intent(Intent.ACTION_SEND);
        if (uri != null) {
            send.setType("image/jpeg");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            send.setType("text/plain");
        }
        send.putExtra(Intent.EXTRA_TEXT, q);
        send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        minimizePopup();
        try {
            startActivity(new Intent(send).setPackage("com.anthropic.claude"));
            toast(uri != null ? "Screenshot sent to Claude. If the question isn't there, paste it: it's copied."
                    : "Question copied. Add a screenshot in Claude if you want.");
        } catch (android.content.ActivityNotFoundException e) {
            try {
                startActivity(Intent.createChooser(send, "Ask Claude").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                toast("The Claude app isn't installed. Pick an app; the question is copied.");
            } catch (Exception e2) { toast("Couldn't open Claude. The question is copied."); }
        }
    }

    /** Saves the screenshot in Pictures/Wingman so Claude can read it. Keeps only the newest one. */
    private android.net.Uri saveShot(Bitmap b) {
        if (Build.VERSION.SDK_INT < 29) return null;
        try {
            android.content.ContentResolver cr = getContentResolver();
            String old = Prefs.get(this).getString("ask_shot", "");
            if (!old.isEmpty()) { try { cr.delete(android.net.Uri.parse(old), null, null); } catch (Exception ignored) {} }
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "wingman_ask_" + System.currentTimeMillis() + ".jpg");
            v.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            v.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Wingman");
            android.net.Uri uri = cr.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return null;
            java.io.OutputStream out = cr.openOutputStream(uri);
            b.compress(Bitmap.CompressFormat.JPEG, 88, out);
            out.close();
            Prefs.get(this).edit().putString("ask_shot", uri.toString()).apply();
            return uri;
        } catch (Exception e) {
            return null;
        }
    }

    /** The point button, and in free mode an "Ask Claude" button next to it. */
    private View pillRow(boolean withAim) {
        boolean free = Prefs.isFree(this);
        if (!free) return aimPill();
        LinearLayout row = new LinearLayout(this);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.setMargins(0, dp(6), dp(6), dp(4));
        row.setLayoutParams(rl);
        if (withAim) {
            TextView aim = aimPill();
            aim.setText("\uD83C\uDFAF Point at something");
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            al.rightMargin = dp(6);
            row.addView(aim, al);
        }
        TextView ask = aimPill();
        ask.setText("\u2728 Ask Claude");
        ask.setTextColor(Theme.TEXT);
        ask.setBackground(Theme.round(Theme.FIELD, dp(20), Theme.FIB[3], dp(1)));
        ask.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { askClaude(); } });
        row.addView(ask, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    // ---------- pop-up ----------

    private void removePopup() {
        if (popup != null) {
            try { wm.removeView(popup); } catch (Exception ignored) {}
            popup = null;
        }
        minimized = null;
        setBadge(false);
    }

    /** Hides the card but keeps it; tapping the bubble brings it back. */
    private void minimizePopup() {
        if (popup == null) return;
        try { wm.removeView(popup); } catch (Exception ignored) {}
        minimized = popup;
        popup = null;
        setBadge(true);
    }

    private void restorePopup() {
        if (minimized == null || popupLp == null) return;
        popup = minimized;
        minimized = null;
        setBadge(false);
        wm.addView(popup, popupLp);
    }

    /** A small accent ring on the bubble while tips are minimised. */
    private void setBadge(boolean on) {
        if (bubbleRing != null) bubbleRing.setStroke(dp(on ? 4 : 2), on ? Theme.FIB[4] : Theme.FIB[0]);
    }

    private TextView headButton(String s, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(s);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        b.setTextColor(Theme.MUTED);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        return b;
    }

    /** Card with a slim header: mascot + short title, then rescan, minimise and close. */
    private LinearLayout newCard(String title) {
        if (popup != null) { try { wm.removeView(popup); } catch (Exception ignored) {} popup = null; }
        minimized = null;
        setBadge(false);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(8), dp(8), dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.Drawable m = getResources().getDrawable(R.drawable.mascot, null);
        android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageDrawable(m);
        head.addView(iv, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView t = new TextView(this);
        t.setText(title);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setTextColor(Theme.TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(8), 0, dp(4), 0);
        head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(40), dp(40));
        head.addView(headButton("\u21BB", new View.OnClickListener() { @Override public void onClick(View v) {
            removePopup(); onBubbleTap(); } }), blp);
        head.addView(headButton("\u2013", new View.OnClickListener() { @Override public void onClick(View v) {
            minimizePopup(); } }), blp);
        head.addView(headButton("\u2715", new View.OnClickListener() { @Override public void onClick(View v) {
            removePopup(); } }), blp);
        head.setOnTouchListener(new View.OnTouchListener() {
            float downY; int startY;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (popup == null || popupLp == null) return false;
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { downY = e.getRawY(); startY = popupLp.y; return true; }
                if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    popupLp.y = Math.max(0, startY + (int) (e.getRawY() - downY));
                    wm.updateViewLayout(popup, popupLp);
                    return true;
                }
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    Prefs.get(OverlayService.this).edit().putInt("popup_y", popupLp.y).apply();
                    return true;
                }
                return false;
            }
        });
        card.addView(head);
        return card;
    }

    private void showCard(LinearLayout card) {
        ScrollView sv = new ScrollView(this);
        sv.setBackground(Theme.round(Theme.CARD, dp(20), Theme.FIELD, dp(1)));
        sv.setElevation(dp(10));
        sv.addView(card);
        DisplayMetrics m = getResources().getDisplayMetrics();
        int width = m.widthPixels - dp(24);
        sv.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = Math.min((int) (m.heightPixels * 0.38), sv.getMeasuredHeight());
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(width, h, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = Prefs.get(this).getInt("popup_y", dp(36)); // top by default, so Like/Pass stay free; drag the header to move
        popup = sv;
        popupLp = lp;
        wm.addView(sv, lp);
    }

    private TextView line(String s, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setLineSpacing(0, 1.1f);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(2), dp(6), dp(6), 0);
        return tv;
    }

    private void showMessage(String msg) {
        LinearLayout card = newCard("Wingman");
        card.addView(line(msg, Theme.TEXT, false));
        showCard(card);
    }

    private void showTips(JSONObject r) {
        String screen = r.optString("screen");
        String app = r.optString("app");
        String known = knownApp(this); // the phone knows the app better than the screenshot does
        if (known != null) app = known;
        else if (isDating(app)) Prefs.get(this).edit().putString("last_app", app).apply();
        boolean chat = "chat".equals(screen);
        boolean profile = "profile".equals(screen);
        String verdict = r.optString("type_verdict");

        String title;
        if (focusMode || chat) title = "\uD83D\uDCAC Message ideas";
        else if ("my_profile".equals(screen)) title = "Your profile";
        else if ("off_type".equals(verdict)) title = "Not your type";
        else if ("partial".equals(verdict)) title = "Partly your type";
        else if ("match".equals(verdict)) title = "Your type";
        else title = r.optString("headline", "Wingman");
        if (profile && !r.optBoolean("profile_complete") && !focusMode) title += "  \u00B7  scroll verder";
        if (Prefs.isFree(this) && !title.contains("(free)")) title += "  \u00B7  free";
        LinearLayout card = newCard(title);
        card.addView(pillRow(true));

        // Profile pop-up: is she your type, and anything to watch out for.
        if (profile && !focusMode) {
            String typeNote = r.optString("type_note");
            if (!"unknown".equals(verdict) && !typeNote.isEmpty()) {
                int c = "off_type".equals(verdict) ? Theme.FIB[0] : "partial".equals(verdict) ? Theme.FIB[3] : Color.parseColor("#5BD17A");
                card.addView(line(typeNote, c, false));
            }
        }
        String flags = r.optString("red_flags");
        if (!flags.isEmpty()) card.addView(line("Watch out: " + flags, Theme.FIB[0], true));

        // Chat pop-up: how your last message comes across, and what to say next.
        if (chat || focusMode) {
            if (r.optBoolean("desperate")) card.addView(line("Sounds desperate: " + r.optString("desperate_note"), Theme.FIB[0], true));
            String next = r.optString("next_move");
            if (chat && !next.isEmpty()) card.addView(line("Next: " + next, Theme.FIB[4], false));
        }

        JSONArray sug = r.optJSONArray("suggestions");
        boolean wantMsgs;
        if (focusMode) wantMsgs = true;                         // you pointed at something: always
        else if ("my_profile".equals(screen)) wantMsgs = true;  // rewrites for your own profile
        else if (chat) wantMsgs = !"breeze".equals(app);        // chats get messages, Breeze never
        else if (profile) wantMsgs = r.optBoolean("profile_complete") && ("hinge".equals(app)
                || ("tinder".equals(app) && Prefs.get(this).getBoolean(Prefs.TINDER_MSGS, false)));
        else wantMsgs = false;
        if (wantMsgs && sug != null && sug.length() > 0) {
            for (int i = 0; i < Math.min(3, sug.length()); i++) {
                final String s = sug.optString(i);
                TextView tv = new TextView(this);
                tv.setText(s);
                tv.setTextColor(Theme.TEXT);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                tv.setPadding(dp(12), dp(8), dp(12), dp(8));
                tv.setBackground(Theme.round(Theme.FIELD, dp(14), 0, 0));
                tv.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("wingman", s));
                    toast("Copied. Paste it and send it yourself.");
                    minimizePopup();
                } });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, dp(8), dp(6), 0);
                card.addView(tv, lp);
            }
        }

        final String person = r.optString("person_summary");
        if ("profile".equals(r.optString("screen")) && !person.isEmpty() && !SwipeWatcher.isOn(this)) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            row.setPadding(dp(2), dp(10), dp(6), 0);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(52), dp(36));
            sl.leftMargin = dp(6);
            row.addView(swipeButton("\uD83D\uDC4D", true, person), sl);
            row.addView(swipeButton("\uD83D\uDC4E", false, person), sl);
            card.addView(row);
        }
        showCard(card);
    }

    private TextView swipeButton(String label, final boolean liked, final String person) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setBackground(Theme.round(Theme.FIELD, dp(18), 0, 0));
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            TipLog.addSwipe(OverlayService.this, liked, person);
            int n = TipLog.swipeCount(OverlayService.this);
            toast("Noted (" + n + " so far). Now swipe in the app yourself.");
            removePopup();
        } });
        return b;
    }

    private void logTips(JSONObject r) {
        StringBuilder sb = new StringBuilder();
        sb.append("Screen: ").append(r.optString("screen")).append('\n');
        sb.append("Saw: ").append(r.optString("headline")).append('\n');
        if (!r.optString("person_summary").isEmpty()) sb.append("Person: ").append(r.optString("person_summary")).append('\n');
        sb.append("Type: ").append(r.optString("type_verdict")).append(" - ").append(r.optString("type_note")).append('\n');
        if (r.optBoolean("desperate")) sb.append("Desperate flag: ").append(r.optString("desperate_note")).append('\n');
        JSONArray sug = r.optJSONArray("suggestions");
        if (sug != null) for (int i = 0; i < sug.length(); i++) sb.append("Suggested: ").append(sug.optString(i)).append('\n');
        if (!r.optString("next_move").isEmpty()) sb.append("Next move: ").append(r.optString("next_move")).append('\n');
        if (!r.optString("red_flags").isEmpty()) sb.append("Red flags: ").append(r.optString("red_flags")).append('\n');
        if (!r.optString("tip").isEmpty()) sb.append("Tip: ").append(r.optString("tip")).append('\n');
        TipLog.add(this, sb.toString());
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    public void onDestroy() {
        running = false;
        instance = null;
        main.removeCallbacksAndMessages(null);
        removePopup();
        if (bubble != null) { try { wm.removeView(bubble); } catch (Exception ignored) {} bubble = null; }
        if (display != null) display.release();
        if (projection != null) projection.stop();
        bg.post(new Runnable() { @Override public void run() {
            if (latest != null) { latest.close(); latest = null; }
            if (reader != null) reader.close();
            bgThread.quitSafely();
        } });
        super.onDestroy();
    }
}
