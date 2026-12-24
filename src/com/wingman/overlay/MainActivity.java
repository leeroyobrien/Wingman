package com.wingman.overlay;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.graphics.Bitmap;
import android.provider.MediaStore;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int REQ_CAPTURE = 1;
    private static final int REQ_NOTIF = 2;
    private static final int REQ_PHOTOS = 3;
    private static final int MAX_PHOTOS = 20;

    private EditText apiKey, myType, aboutMe, language, limit, goodSigns, dealbreakers, ageMin, ageMax;
    private TextView status, stats;
    private TextView photoBtn;
    private String pendingApp; // dating app to open once the bubble is on

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashLog.install(this);
        SharedPreferences p = Prefs.get(this);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.BG);

        pages = new android.widget.FrameLayout(this);
        root.addView(pages, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        pageViews[0] = page(buildHome());
        pageViews[1] = page(buildTools());
        pageViews[2] = page(buildSettings());
        for (View v : pageViews) pages.addView(v);

        // bottom tabs
        LinearLayout tabs = new LinearLayout(this);
        tabs.setBackgroundColor(Theme.CARD);
        String[] names = {"Home", "Tools", "Settings"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(names[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t.setPadding(0, dp(16), 0, dp(16));
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showPage(idx); } });
            tabViews[i] = t;
            tabs.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        root.addView(tabs);
        showPage(0);

        setContentView(root);
        getWindow().setStatusBarColor(Theme.BG);
        getWindow().setNavigationBarColor(Theme.CARD);
    }

    private LinearLayout root;
    private android.widget.FrameLayout pages;
    private final View[] pageViews = new View[3];
    private final TextView[] tabViews = new TextView[3];
    private Button bubbleBtn, watcherBtn;
    private TextView statChecks, statLiked, statMinutes;

    private void showPage(int idx) {
        for (int i = 0; i < 3; i++) {
            pageViews[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
            tabViews[i].setTextColor(i == idx ? Theme.FIB[0] : Theme.MUTED);
            tabViews[i].setTypeface(i == idx ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
    }

    private View page(LinearLayout content) {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Theme.BG);
        content.setPadding(dp(20), dp(24), dp(20), dp(24));
        sv.addView(content);
        return sv;
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private TextView pageTitle(LinearLayout parent, String text, boolean mascot) {
        TextView title = new TextView(this);
        title.setText(text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(Theme.TEXT);
        title.setGravity(Gravity.CENTER_VERTICAL);
        if (mascot) {
            android.graphics.drawable.Drawable m = getResources().getDrawable(R.drawable.mascot, null);
            m.setBounds(0, 0, dp(40), dp(40));
            title.setCompoundDrawables(m, null, null, null);
            title.setCompoundDrawablePadding(dp(10));
        }
        parent.addView(title);
        // thin Fibonacci colour line
        LinearLayout bar = new LinearLayout(this);
        for (int c : Theme.FIB) {
            View sw = new View(this);
            sw.setBackgroundColor(c);
            bar.addView(sw, new LinearLayout.LayoutParams(0, dp(2), 1));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(120), dp(2));
        lp.setMargins(0, dp(10), 0, dp(24));
        parent.addView(bar, lp);
        return title;
    }

    private TextView label(LinearLayout parent, String s) {
        TextView h = new TextView(this);
        h.setText(s);
        h.setTextColor(Theme.MUTED);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        h.setPadding(0, dp(8), 0, dp(10));
        parent.addView(h);
        return h;
    }

    private LinearLayout buildHome() {
        LinearLayout c = column();
        pageTitle(c, "Wingman", true);
        TextView ver = new TextView(this);
        ver.setText("Version " + Updater.currentCode(this) + "  \u00B7  updated from GitHub \u2705");
        ver.setTextColor(Theme.FIB[4]);
        ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        ver.setPadding(0, 0, 0, dp(16));
        c.addView(ver);

        // three small numbers
        LinearLayout nums = new LinearLayout(this);
        statChecks = stat(nums, "checks this week", true);
        statLiked = stat(nums, "liked this week", true);
        statMinutes = stat(nums, "minutes today", false);
        c.addView(nums);
        stats = new TextView(this); // kept for the full summary text, not shown

        label(c, "Open a dating app");
        LinearLayout apps = new LinearLayout(this);
        tiles[0] = appButton("Tinder", "com.tinder", Theme.FIB[0]);
        tiles[1] = appButton("Hinge", "co.hinge.app", Theme.FIB[2]);
        tiles[2] = appButton("Breeze", "social.breeze.breeze_app", Theme.FIB[4]);
        apps.addView(tiles[0], tileLp(true));
        apps.addView(tiles[1], tileLp(true));
        apps.addView(tiles[2], tileLp(false));
        c.addView(apps);

        bubbleBtn = button("Start the bubble", Theme.FIB[0], true);
        bubbleBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            if (OverlayService.running) {
                startService(new Intent(MainActivity.this, OverlayService.class).setAction(OverlayService.ACTION_STOP));
                OverlayService.running = false;
                refreshBubbleButton();
        watcherBtn.setVisibility(SwipeWatcher.isOn(MainActivity.this) ? View.GONE : View.VISIBLE);
            } else {
                startBubble();
            }
        } });
        LinearLayout.LayoutParams blp = fullLp();
        blp.topMargin = dp(28);
        c.addView(bubbleBtn, blp);
        TextView how = new TextView(this);
        how.setText("Tap the paperclip for tips. To get messages about one thing, like a photo, a prompt or a message, "
                + "tap \uD83C\uDFAF Point at something in the pop-up (or hold the paperclip) and draw a box around it.");
        how.setTextColor(Theme.MUTED);
        how.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        how.setPadding(dp(4), dp(10), dp(4), 0);
        c.addView(how);

        status = new TextView(this);
        status.setTextColor(Theme.MUTED);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        status.setPadding(0, dp(12), 0, 0);
        status.setGravity(Gravity.CENTER_HORIZONTAL);
        status.setText("");
        c.addView(status);

        watcherBtn = button("Turn on automatic mode", Theme.FIB[2], false);
        watcherBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Automatic mode")
                    .setMessage("Wingman then notices when you tap Like or Pass and checks the next profile by itself, "
                            + "so you don't have to tap the paperclip each time.\n\n"
                            + "On the next screen: Installed apps (or Downloaded apps) > Wingman like detector > turn it on.\n\n"
                            + "If Android says it's a restricted setting: go to Settings > Apps > Wingman, tap \u22EE (top right) > "
                            + "Allow restricted settings, then try again.")
                    .setPositiveButton("Open settings", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        }
                    })
                    .setNegativeButton("Not now", null)
                    .show();
        } });
        LinearLayout.LayoutParams wlp = fullLp();
        wlp.topMargin = dp(10);
        c.addView(watcherBtn, wlp);
        return c;
    }

    private TextView stat(LinearLayout parent, String what, boolean gap) {
        LinearLayout box = column();
        box.setBackground(Theme.round(Theme.CARD, dp(16), 0, 0));
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView n = new TextView(this);
        n.setText("0");
        n.setTextColor(Theme.TEXT);
        n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        box.addView(n);
        TextView w = new TextView(this);
        w.setText(what);
        w.setTextColor(Theme.MUTED);
        w.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        box.addView(w);
        parent.addView(box, tileLp(gap));
        return n;
    }

    private void refreshBubbleButton() {
        if (bubbleBtn == null) return;
        boolean on = OverlayService.running;
        bubbleBtn.setText(on ? "Stop the bubble" : "Start the bubble");
        bubbleBtn.setBackground(on ? Theme.round(Color.TRANSPARENT, dp(14), Theme.FIB[0], dp(1))
                : Theme.round(Theme.FIB[0], dp(14), 0, 0));
        bubbleBtn.setTextColor(on ? Theme.FIB[0] : Color.WHITE);
    }

    private LinearLayout buildTools() {
        LinearLayout c = column();
        pageTitle(c, "Tools", false);
        LinearLayout list = column();
        list.setBackground(Theme.round(Theme.CARD, dp(18), 0, 0));
        c.addView(list);

        photoBtn = row(list, "Pick my best photos", "Choose photos, get the best ones in order", true);
        photoBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pickPhotos(); } });
        final TextView learn = row(list, "Work out my type", "From the profiles you rated \uD83D\uDC4D / \uD83D\uDC4E", true);
        learn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { workOutType(learn); } });
        TextView algo = row(list, "How the algorithms work", "Tinder, Hinge and Breeze tips", true);
        algo.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            TextView tv = new TextView(MainActivity.this);
            tv.setText(AlgoTips.TEXT);
            tv.setPadding(dp(20), dp(12), dp(20), dp(12));
            tv.setTextIsSelectable(true);
            ScrollView sv = new ScrollView(MainActivity.this);
            sv.addView(tv);
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("How the algorithms work")
                    .setView(sv)
                    .setPositiveButton("Got it", null)
                    .show();
        } });
        TextView share = row(list, "Share tip log", "Send everything the bubble said to Claude", true);
        share.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            String log = TipLog.read(MainActivity.this);
            if (log.isEmpty()) { toast("No tips logged yet"); return; }
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "My Wingman tip log:\n\n" + log);
            startActivity(Intent.createChooser(send, "Share tip log"));
        } });

        TextView wlog = row(list, "Share detection log", "What automatic mode saw you tap (for fixing it)", false);
        wlog.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            String log = Prefs.get(MainActivity.this).getString("watch_log", "");
            String head = "Automatic mode on: " + SwipeWatcher.isOn(MainActivity.this) + "\n";
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Wingman detection log\n" + head + (log.isEmpty() ? "(nothing seen yet)" : log));
            startActivity(Intent.createChooser(send, "Share detection log"));
        } });

        label(c, "");
        TextView clearSwipes = link(c, "Forget my ratings");
        clearSwipes.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            TipLog.clearSwipes(MainActivity.this); toast("Ratings forgotten");
        } });
        TextView clear = link(c, "Clear tip log");
        clear.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            TipLog.clear(MainActivity.this); toast("Log cleared");
        } });
        return c;
    }

    /** A list row; returns the title view (clicks on the whole row go to it). */
    private TextView row(LinearLayout list, String title, String sub, boolean divider) {
        LinearLayout r = column();
        r.setPadding(dp(16), dp(14), dp(16), dp(14));
        final TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(Theme.TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        r.addView(t);
        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(Theme.MUTED);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        r.addView(s);
        r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { t.performClick(); } });
        list.addView(r);
        if (divider) {
            View d = new View(this);
            d.setBackgroundColor(Theme.FIELD);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
            lp.setMargins(dp(16), 0, dp(16), 0);
            list.addView(d, lp);
        }
        return t;
    }

    private TextView link(LinearLayout parent, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Theme.MUTED);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setPadding(dp(4), dp(12), dp(4), dp(12));
        parent.addView(t);
        return t;
    }

    private LinearLayout buildSettings() {
        LinearLayout set = column();
        pageTitle(set, "Settings", false);
        final android.widget.Switch free = new android.widget.Switch(this);
        free.setText("Free mode: no API key, no AI. Wingman reads the profile on your phone and picks openers "
                + "from its own list. \u2728 Ask Claude sends the screenshot to the free Claude app.");
        free.setTextColor(Theme.TEXT);
        free.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        free.setPadding(0, dp(8), 0, dp(4));
        free.setChecked(Prefs.isFree(this));
        free.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Prefs.get(MainActivity.this).edit().putBoolean(Prefs.FREE_MODE, on).apply();
                if (!on && Prefs.str(MainActivity.this, Prefs.API_KEY).isEmpty() && apiKey.getText().toString().trim().isEmpty()) {
                    toast("Add your Claude API key below to switch free mode off");
                }
            }
        });
        set.addView(free);
        goodSigns = field(set, "Free mode: good signs (comma separated)", "goth, tattoos, dog, sarcastic",
                Prefs.str(this, Prefs.GOOD_SIGNS), true);
        dealbreakers = field(set, "Free mode: dealbreakers (comma separated)", "words that mean no",
                Prefs.str(this, Prefs.DEALBREAKERS), true);
        ageMin = field(set, "Age from", "20", Prefs.str(this, Prefs.AGE_MIN), false);
        ageMin.setInputType(InputType.TYPE_CLASS_NUMBER);
        ageMax = field(set, "Age to", "28", Prefs.str(this, Prefs.AGE_MAX), false);
        ageMax.setInputType(InputType.TYPE_CLASS_NUMBER);
        apiKey = field(set, "Claude API key (optional in free mode)", "sk-ant-...", Prefs.str(this, Prefs.API_KEY), false);
        apiKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        myType = field(set, "My type", "Who you're looking for", Prefs.str(this, Prefs.MY_TYPE), true);
        aboutMe = field(set, "About me", "Helps it write in your style", Prefs.str(this, Prefs.ABOUT_ME), true);
        language = field(set, "Tip language", "Empty = same as the chat", Prefs.str(this, Prefs.LANGUAGE), false);
        limit = field(set, "Daily limit in minutes (0 = no limit)", "45", String.valueOf(Prefs.limitMinutes(this)), false);
        limit.setInputType(InputType.TYPE_CLASS_NUMBER);
        final android.widget.Switch tinderMsgs = new android.widget.Switch(this);
        tinderMsgs.setText("Opener ideas on Tinder profiles (chats always get them)");
        tinderMsgs.setTextColor(Theme.TEXT);
        tinderMsgs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tinderMsgs.setPadding(0, dp(16), 0, 0);
        tinderMsgs.setChecked(Prefs.get(this).getBoolean(Prefs.TINDER_MSGS, false));
        tinderMsgs.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Prefs.get(MainActivity.this).edit().putBoolean(Prefs.TINDER_MSGS, on).apply();
            }
        });
        set.addView(tinderMsgs);

        Button save = button("Save", Theme.FIB[0], true);
        save.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { save(); toast("Saved"); } });
        LinearLayout.LayoutParams slp = fullLp();
        slp.topMargin = dp(20);
        set.addView(save, slp);

        TextView test = link(set, "Test my setup");
        test.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { testSetup(); } });
        TextView upd = link(set, "Check for updates  \u00B7  version " + Updater.currentCode(this));
        upd.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { checkUpdate(true); } });
        return set;
    }

    // ---------- layout helpers ----------

    private LinearLayout card(LinearLayout parent, String heading) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        c.setBackground(Theme.round(Theme.CARD, dp(18), 0, 0));
        if (heading != null) {
            TextView h = new TextView(this);
            h.setText(heading.toUpperCase(java.util.Locale.ROOT));
            h.setTextColor(Theme.MUTED);
            h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            h.setLetterSpacing(0.12f);
            h.setPadding(0, 0, 0, dp(10));
            c.addView(h);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        parent.addView(c, lp);
        return c;
    }

    private void hint(LinearLayout parent, String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Theme.MUTED);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setPadding(0, 0, 0, dp(10));
        parent.addView(t);
    }

    /** filled = solid colour button; otherwise an outlined one. */
    private Button button(String label, int color, boolean filled) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(48));
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        if (filled) {
            b.setBackground(Theme.round(color, dp(14), 0, 0));
            b.setTextColor(Theme.onColor(color));
        } else {
            b.setBackground(Theme.round(Color.TRANSPARENT, dp(14), color, dp(1)));
            b.setTextColor(color == Theme.MUTED ? Theme.TEXT : color);
        }
        return b;
    }

    private LinearLayout.LayoutParams tileLp(boolean gapAfter) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (gapAfter) lp.rightMargin = dp(8);
        return lp;
    }

    private LinearLayout.LayoutParams fullLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        return lp;
    }

    private final Button[] tiles = new Button[3];

    private Button appButton(String label, final String pkg, int color) {
        Button b = button(label, color, false);
        b.setBackground(Theme.round(Theme.CARD, dp(16), 0, 0));
        b.setTextColor(color);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setMinHeight(dp(64));
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openApp(pkg); } });
        return b;
    }

    private void openApp(String pkg) {
        Prefs.get(this).edit().putString("last_app", Prefs.appFor(pkg)).apply();
        if (getPackageManager().getLaunchIntentForPackage(pkg) == null) {
            toast("That app isn't installed. Opening the Play Store.");
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)));
            } catch (Exception e) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg)));
            }
            return;
        }
        if (OverlayService.running) { launch(pkg); return; }
        pendingApp = pkg;
        startBubble();
    }

    private void launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** Looks for a newer version on GitHub. quiet=false shows "up to date" messages. */
    private void checkUpdate(final boolean loud) {
        if (!loud) {
            long last = Prefs.get(this).getLong("update_checked", 0);
            if (System.currentTimeMillis() - last < 6 * 3600000L) return;
        }
        Prefs.get(this).edit().putLong("update_checked", System.currentTimeMillis()).apply();
        if (loud) toast("Checking for updates...");
        new Thread(new Runnable() { @Override public void run() {
            JSONObject rel = null; String err = null;
            try { rel = Updater.latest(MainActivity.this); } catch (Exception e) { err = e.getMessage(); }
            final JSONObject fr = rel; final String fe = err;
            runOnUiThread(new Runnable() { @Override public void run() {
                if (fe != null) { if (loud) toast("Couldn't check: " + fe); return; }
                if (fr == null || fr.optLong("code") <= Updater.currentCode(MainActivity.this)) {
                    if (loud) toast("You have the newest version");
                    return;
                }
                String notes = fr.optString("notes");
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("New Wingman version " + fr.optLong("code"))
                        .setMessage((notes.isEmpty() ? "" : notes + "\n\n") + "Install it now? Your settings stay.")
                        .setPositiveButton("Update", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { doUpdate(fr); }
                        })
                        .setNegativeButton("Later", null)
                        .show();
            } });
        } }).start();
    }

    private void doUpdate(final JSONObject rel) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            toast("Allow Wingman to install updates, then tap Update again");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }
        toast("Downloading the update...");
        new Thread(new Runnable() { @Override public void run() {
            String err = null;
            try { Updater.install(MainActivity.this, rel); } catch (Exception e) { err = e.getMessage(); }
            final String fe = err;
            if (fe != null) runOnUiThread(new Runnable() { @Override public void run() { toast("Update failed: " + fe); } });
        } }).start();
    }

    private void testSetup() {
        save();
        final StringBuilder sb = new StringBuilder();
        sb.append(Settings.canDrawOverlays(this) ? "\u2705 Allowed to show the bubble over other apps\n"
                : "\u274C Not allowed to show over other apps yet (Start will ask)\n");
        if (Build.VERSION.SDK_INT >= 33) {
            sb.append(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                    ? "\u2705 Notifications allowed\n" : "\u26A0\uFE0F Notifications not allowed (OK, but you won't see the Stop button)\n");
        }
        sb.append("Android ").append(Build.VERSION.RELEASE).append(", ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        sb.append("Checking your Claude API key...");
        final AlertDialog d = new AlertDialog.Builder(this).setTitle("Setup check")
                .setMessage(sb.toString()).setPositiveButton("OK", null).show();
        new Thread(new Runnable() { @Override public void run() {
            String r;
            try { ClaudeClient.ping(MainActivity.this); r = "\u2705 Claude API key works"; }
            catch (Exception e) { r = "\u274C Claude problem: " + e.getMessage(); }
            final String fr = r;
            runOnUiThread(new Runnable() { @Override public void run() {
                String base = sb.toString().replace("Checking your Claude API key...", "");
                d.setMessage(base + fr);
            } });
        } }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkUpdate(false);
        final String crash = CrashLog.take(this);
        if (!crash.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Wingman ran into a problem")
                    .setMessage("Please share this with Claude so it can be fixed:\n\n" + crash)
                    .setPositiveButton("Share", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dd, int w) {
                            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, "Wingman error:\n" + crash), "Share error"));
                        }
                    })
                    .setNegativeButton("Close", null)
                    .show();
        }
        stats.setText(TipLog.weekStats(this));
        int[] n = TipLog.lastNumbers;
        statChecks.setText(String.valueOf(n[0]));
        statLiked.setText(String.valueOf(n[2]));
        int lim = Prefs.limitMinutes(this);
        statMinutes.setText((Prefs.usedToday(this) / 60000L) + (lim > 0 ? "/" + lim : ""));
        for (int i = 0; i < 3; i++) {
            if (tiles[i] == null) continue;
            String a = Prefs.APPS[i];
            String mins = (Prefs.appUsed(this, a) / 60000L) + (lim > 0 ? "/" + (Prefs.shareMs(this) / 60000L) : "") + " min";
            tiles[i].setText(Prefs.nameOf(a) + "\n" + mins);
            tiles[i].setAllCaps(false);
        }
        refreshBubbleButton();
        watcherBtn.setVisibility(SwipeWatcher.isOn(this) ? View.GONE : View.VISIBLE);
    }

    private EditText field(LinearLayout parent, String label, String hint, String value, boolean multi) {
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(Theme.TEXT);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        l.setPadding(0, dp(10), 0, dp(4));
        parent.addView(l);
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextColor(Theme.TEXT);
        e.setHintTextColor(Theme.MUTED);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        e.setBackground(Theme.round(Theme.FIELD, dp(12), 0, 0));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(2);
            e.setGravity(Gravity.TOP | Gravity.START);
        } else {
            e.setSingleLine(true);
        }
        parent.addView(e);
        return e;
    }

    private void save() {
        Prefs.get(this).edit()
                .putString(Prefs.API_KEY, apiKey.getText().toString().trim())
                .putString(Prefs.MY_TYPE, myType.getText().toString().trim())
                .putString(Prefs.ABOUT_ME, aboutMe.getText().toString().trim())
                .putString(Prefs.LANGUAGE, language.getText().toString().trim())
                .putString(Prefs.LIMIT_MIN, limit.getText().toString().trim())
                .putString(Prefs.GOOD_SIGNS, goodSigns.getText().toString().trim())
                .putString(Prefs.DEALBREAKERS, dealbreakers.getText().toString().trim())
                .putString(Prefs.AGE_MIN, ageMin.getText().toString().trim())
                .putString(Prefs.AGE_MAX, ageMax.getText().toString().trim())
                .apply();
    }

    private void startBubble() {
        save();
        if (Prefs.limitReached(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("That's enough swiping for today")
                    .setMessage("You've used your " + Prefs.limitMinutes(this) + " minutes on the dating apps today. "
                            + "The bubble is back tomorrow. Go bake something, game a bit or open a book.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        if (Prefs.isFree(this) && !SwipeWatcher.isOn(this)) {
            toast("Free mode works best with automatic mode on: that's how it reads the profile");
        }
        if (!Settings.canDrawOverlays(this)) {
            toast("Allow Wingman to \"display over other apps\", then come back and press Start again");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            return; // continues in onRequestPermissionsResult
        }
        askCapture();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] perms, int[] results) {
        if (requestCode == REQ_NOTIF) askCapture(); // works even if they said no
    }

    private void askCapture() {
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    private void pickPhotos() {
        save();
        Intent i;
        if (Build.VERSION.SDK_INT >= 33) {
            i = new Intent(MediaStore.ACTION_PICK_IMAGES);
            i.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MAX_PHOTOS);
        } else {
            i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        toast("Choose up to " + MAX_PHOTOS + " photos of yourself");
        startActivityForResult(i, REQ_PHOTOS);
    }

    private void onPhotosPicked(Intent data) {
        final List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            ClipData cd = data.getClipData();
            for (int k = 0; k < cd.getItemCount() && uris.size() < MAX_PHOTOS; k++) uris.add(cd.getItemAt(k).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.size() < 2) { toast("Pick at least 2 photos so there is something to compare"); return; }
        photoBtn.setEnabled(false);
        photoBtn.setText("Looking at your " + uris.size() + " photos...");
        new Thread(new Runnable() { @Override public void run() {
            JSONObject res = null; String err = null;
            try {
                List<Bitmap> small = new ArrayList<>();
                for (Uri u : uris) small.add(BestPhotos.loadScaled(MainActivity.this, u, 768));
                res = ClaudeClient.rankPhotos(MainActivity.this, small);
            } catch (Exception e) { err = e.getMessage(); }
            final JSONObject fr = res; final String fe = err;
            runOnUiThread(new Runnable() { @Override public void run() {
                photoBtn.setEnabled(true);
                photoBtn.setText("Pick my best photos");
                if (fr == null) toast("Oops: " + fe); else showPhotoPicks(fr, uris);
            } });
        } }).start();
    }

    private void showPhotoPicks(JSONObject r, List<Uri> uris) {
        final ArrayList<Uri> ordered = new ArrayList<>();
        StringBuilder msg = new StringBuilder();
        JSONArray picks = r.optJSONArray("picks");
        if (picks != null) {
            for (int k = 0; k < picks.length(); k++) {
                JSONObject p = picks.optJSONObject(k);
                if (p == null) continue;
                int idx = p.optInt("photo") - 1;
                if (idx < 0 || idx >= uris.size() || ordered.contains(uris.get(idx))) continue;
                ordered.add(uris.get(idx));
                msg.append(ordered.size()).append(". Your photo ").append(idx + 1).append(": ")
                        .append(p.optString("why")).append("\n\n");
            }
        }
        if (ordered.isEmpty()) { toast("No good picks found. Try other photos."); return; }
        String tips = r.optString("tips");
        if (!tips.isEmpty()) msg.append("\uD83D\uDCA1 ").append(tips).append("\n\n");
        msg.append("\"Save to album\" puts them in a \"" + BestPhotos.ALBUM + "\" album in this order, with the best one "
                + "newest, so they are at the top when your dating app asks for photos.");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), 0);
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        for (int k = 0; k < ordered.size(); k++) {
            ImageView iv = new ImageView(this);
            try { iv.setImageBitmap(BestPhotos.loadScaled(this, ordered.get(k), 240)); } catch (Exception ignored) {}
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(72), dp(96));
            lp.setMargins(0, 0, dp(6), 0);
            strip.addView(iv, lp);
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.addView(strip);
        box.addView(hs);
        TextView tv = new TextView(this);
        tv.setText(msg.toString());
        tv.setPadding(0, dp(10), 0, 0);
        box.addView(tv);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);

        new AlertDialog.Builder(this)
                .setTitle("Your best " + ordered.size() + " photos, in order")
                .setView(sv)
                .setPositiveButton("Save to album", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { saveAlbum(ordered); }
                })
                .setNeutralButton("Share", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Intent send = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*")
                                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ordered)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        ClipData clip = ClipData.newRawUri("photos", ordered.get(0));
                        for (int k = 1; k < ordered.size(); k++) clip.addItem(new ClipData.Item(ordered.get(k)));
                        send.setClipData(clip);
                        startActivity(Intent.createChooser(send, "Send photos to"));
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void saveAlbum(final List<Uri> ordered) {
        toast("Saving " + ordered.size() + " photos...");
        new Thread(new Runnable() { @Override public void run() {
            String m;
            try {
                int n = BestPhotos.saveInOrder(MainActivity.this, ordered);
                m = "Saved " + n + " photos to the \"" + BestPhotos.ALBUM + "\" album. Open your dating app, edit your "
                        + "photos and pick them from there, best first.";
            } catch (Exception e) { m = "Couldn't save: " + e.getMessage(); }
            final String fm = m;
            runOnUiThread(new Runnable() { @Override public void run() { toast(fm); } });
        } }).start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_PHOTOS) {
            if (resultCode == RESULT_OK && data != null) onPhotosPicked(data);
            return;
        }
        if (requestCode != REQ_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) {
            toast("Screen sharing was not allowed, so the bubble can't see your screen");
            return;
        }
        Intent svc = new Intent(this, OverlayService.class)
                .setAction(OverlayService.ACTION_START)
                .putExtra(OverlayService.EXTRA_CODE, resultCode)
                .putExtra(OverlayService.EXTRA_DATA, data);
        startForegroundService(svc);
        status.setText("Bubble is on. Open your dating app and tap the paperclip.");
        if (pendingApp != null) {
            final String pkg = pendingApp;
            pendingApp = null;
            status.postDelayed(new Runnable() { @Override public void run() { launch(pkg); } }, 600);
        } else {
            moveTaskToBack(true);
        }
    }

    private void workOutType(final TextView btn) {
        save();
        final int n = TipLog.swipeCount(this);
        if (n < 5) {
            toast("Rate at least 5 profiles with \uD83D\uDC4D / \uD83D\uDC4E first (you have " + n + ")");
            return;
        }
        btn.setEnabled(false);
        btn.setText("Thinking about your type...");
        final String current = myType.getText().toString().trim();
        final String swipes = TipLog.readSwipes(this);
        new Thread(new Runnable() { @Override public void run() {
            String result = null, err = null;
            try { result = ClaudeClient.deriveType(MainActivity.this, current, swipes); }
            catch (Exception e) { err = e.getMessage(); }
            final String fr = result, fe = err;
            runOnUiThread(new Runnable() { @Override public void run() {
                btn.setEnabled(true);
                btn.setText("Work out my type");
                if (fr == null) { toast("Oops: " + fe); return; }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Your type, from " + n + " swipes")
                        .setMessage(fr)
                        .setPositiveButton("Use this", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                myType.setText(fr); save(); toast("Your type is updated");
                            }
                        })
                        .setNegativeButton("Keep my own", null)
                        .show();
            } });
        } }).start();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

}
