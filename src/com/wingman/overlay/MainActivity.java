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

    private EditText apiKey, myType, aboutMe, language, limit, token;
    private TextView status, stats;
    private Button photoBtn;
    private String pendingApp; // dating app to open once the bubble is on

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashLog.install(this);
        SharedPreferences p = Prefs.get(this);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(20), dp(16), dp(32));
        col.setBackgroundColor(Theme.BG);

        // ---- header ----
        TextView title = new TextView(this);
        title.setText("Wingman");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        title.setTextColor(Theme.TEXT);
        android.graphics.drawable.Drawable mascot = getResources().getDrawable(R.drawable.mascot, null);
        mascot.setBounds(0, 0, dp(44), dp(44));
        title.setCompoundDrawables(mascot, null, null, null);
        title.setCompoundDrawablePadding(dp(10));
        title.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(title);
        LinearLayout bar = new LinearLayout(this);
        for (int c : Theme.FIB) {
            View sw = new View(this);
            sw.setBackgroundColor(c);
            bar.addView(sw, new LinearLayout.LayoutParams(0, dp(4), 1));
        }
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
        barLp.setMargins(0, dp(6), 0, dp(14));
        col.addView(bar, barLp);

        stats = new TextView(this);
        stats.setTextColor(Theme.TEXT);
        stats.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        stats.setLineSpacing(0, 1.2f);
        LinearLayout statsCard = card(col, null);
        statsCard.setBackground(Theme.round(Theme.CARD, dp(18), Theme.FIB[0], dp(1)));
        statsCard.addView(stats);

        // ---- dating apps ----
        LinearLayout appsCard = card(col, "Open a dating app");
        hint(appsCard, "The bubble turns on and comes along.");
        LinearLayout apps = new LinearLayout(this);
        apps.setOrientation(LinearLayout.HORIZONTAL);
        apps.addView(appButton("\uD83D\uDD25\nTinder", "com.tinder", Theme.FIB[0]), tileLp(true));
        apps.addView(appButton("\uD83D\uDCAC\nHinge", "co.hinge.app", Theme.FIB[1]), tileLp(true));
        apps.addView(appButton("\uD83C\uDF78\nBreeze", "social.breeze.breeze_app", Theme.FIB[2]), tileLp(false));
        appsCard.addView(apps);

        // ---- bubble ----
        LinearLayout bubbleCard = card(col, "Bubble");
        LinearLayout row = new LinearLayout(this);
        Button start = button("Start", Theme.FIB[0], true);
        start.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startBubble(); } });
        Button stop = button("Stop", Theme.FIB[0], false);
        stop.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            startService(new Intent(MainActivity.this, OverlayService.class).setAction(OverlayService.ACTION_STOP));
            status.setText("Bubble stopped.");
        } });
        row.addView(start, tileLp(true));
        row.addView(stop, tileLp(false));
        bubbleCard.addView(row);
        status = new TextView(this);
        status.setTextColor(Theme.MUTED);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        status.setPadding(0, dp(10), 0, 0);
        status.setText("When Android asks what to share, choose \"Entire screen\". Some dating apps block "
                + "screenshots on certain screens; the bubble tells you when it only sees black.");
        bubbleCard.addView(status);

        // ---- tools ----
        LinearLayout tools = card(col, "Tools");
        photoBtn = button("\uD83D\uDCF8  Pick my best profile photos", Theme.FIB[3], true);
        photoBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pickPhotos(); } });
        tools.addView(photoBtn, fullLp());
        final Button learn = button("\uD83D\uDC98  Work out my type from my swipes", Theme.FIB[4], true);
        learn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { workOutType(learn); } });
        tools.addView(learn, fullLp());
        Button algo = button("\uD83E\uDDE0  How the apps' algorithms work", Theme.FIB[5], true);
        algo.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            TextView tv = new TextView(MainActivity.this);
            tv.setText(AlgoTips.TEXT);
            tv.setPadding(dp(20), dp(12), dp(20), dp(12));
            tv.setTextIsSelectable(true);
            ScrollView sv = new ScrollView(MainActivity.this);
            sv.addView(tv);
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Tinder, Hinge and Breeze")
                    .setView(sv)
                    .setPositiveButton("Got it", null)
                    .show();
        } });
        tools.addView(algo, fullLp());
        Button share = button("Share tip log with Claude", Theme.FIB[5], false);
        share.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            String log = TipLog.read(MainActivity.this);
            if (log.isEmpty()) { toast("No tips logged yet"); return; }
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "My Wingman tip log:\n\n" + log);
            startActivity(Intent.createChooser(send, "Share tip log"));
        } });
        tools.addView(share, fullLp());
        LinearLayout row2 = new LinearLayout(this);
        Button clearSwipes = button("Forget swipes", Theme.MUTED, false);
        clearSwipes.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            TipLog.clearSwipes(MainActivity.this); toast("Swipes forgotten");
        } });
        Button clear = button("Clear tip log", Theme.MUTED, false);
        clear.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            TipLog.clear(MainActivity.this); toast("Log cleared");
        } });
        row2.addView(clearSwipes, tileLp(true));
        row2.addView(clear, tileLp(false));
        tools.addView(row2, fullLp());

        // ---- settings ----
        LinearLayout set = card(col, "Settings");
        apiKey = field(set, "Claude API key", "sk-ant-...", Prefs.str(this, Prefs.API_KEY), false);
        apiKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        myType = field(set, "My type", "Who you're looking for", Prefs.str(this, Prefs.MY_TYPE), true);
        aboutMe = field(set, "About me", "Helps it write in your style", Prefs.str(this, Prefs.ABOUT_ME), true);
        language = field(set, "Tip language", "Empty = same as the chat", Prefs.str(this, Prefs.LANGUAGE), false);
        limit = field(set, "Daily limit in minutes (0 = no limit)", "45", String.valueOf(Prefs.limitMinutes(this)), false);
        limit.setInputType(InputType.TYPE_CLASS_NUMBER);
        token = field(set, "GitHub token (only if the repo is private)", "Leave empty for a public repo",
                Prefs.get(this).getString(Updater.TOKEN, ""), false);
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout row3 = new LinearLayout(this);
        Button save = button("Save", Theme.FIB[0], true);
        save.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { save(); toast("Saved"); } });
        Button test = button("\uD83D\uDD27 Test setup", Theme.FIB[0], false);
        test.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { testSetup(); } });
        row3.addView(save, tileLp(true));
        row3.addView(test, tileLp(false));
        LinearLayout.LayoutParams r3 = fullLp();
        r3.topMargin = dp(14);
        set.addView(row3, r3);
        Button upd = button("\u2B07\uFE0F Check for updates (you have version " + Updater.currentCode(this) + ")", Theme.FIB[2], false);
        upd.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { checkUpdate(true); } });
        set.addView(upd, fullLp());

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Theme.BG);
        sv.addView(col);
        setContentView(sv);
        getWindow().setStatusBarColor(Theme.BG);
        getWindow().setNavigationBarColor(Theme.BG);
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

    private Button appButton(String label, final String pkg, int color) {
        Button b = button(label, color, true);
        b.setMinHeight(dp(76));
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openApp(pkg); } });
        return b;
    }

    private void openApp(String pkg) {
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
        stats.setText("\uD83D\uDCCA " + TipLog.weekStats(this));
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
                .putString(Updater.TOKEN, token.getText().toString().trim())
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
        if (apiKey.getText().toString().trim().isEmpty()) {
            toast("Add your Claude API key first");
            return;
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
                photoBtn.setText("\uD83D\uDCF8 Pick my best profile photos");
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

    private void workOutType(final Button btn) {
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
                btn.setText("Work out my type from my swipes");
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
