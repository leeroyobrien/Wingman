package com.wingman.overlay;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Checks GitHub releases for a newer Wingman.apk and installs it (Android asks you to confirm). */
public final class Updater {
    public static final String REPO = "leeroyobrien/Wingman";
    public static final String TOKEN = "github_token"; // only needed if the repo is private

    private Updater() {}

    public static long currentCode(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    /** Returns {code, notes, url, api} of the newest release, or null if there is none. */
    public static JSONObject latest(Context c) throws Exception {
        HttpURLConnection h = open(c, "https://api.github.com/repos/" + REPO + "/releases/latest", "application/vnd.github+json");
        int code = h.getResponseCode();
        if (code == 404) throw new Exception("No releases found at github.com/" + REPO);
        if (code == 401 || code == 403) throw new Exception("GitHub said no access (" + code + "). Check the token in settings.");
        if (code >= 400) throw new Exception("GitHub error " + code);
        JSONObject r = new JSONObject(readAll(h.getInputStream()));
        String tag = r.optString("tag_name").replaceAll("[^0-9]", "");
        JSONArray assets = r.optJSONArray("assets");
        if (tag.isEmpty() || assets == null) return null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            if (a.optString("name").endsWith(".apk")) {
                return new JSONObject().put("code", Long.parseLong(tag))
                        .put("notes", r.optString("body"))
                        .put("url", a.optString("browser_download_url"))
                        .put("api", a.optString("url"));
            }
        }
        return null;
    }

    /** Downloads the APK into an install session and asks Android to install it. */
    public static void install(Context c, JSONObject rel) throws Exception {
        String token = Prefs.str(c, TOKEN);
        HttpURLConnection h = token.isEmpty()
                ? open(c, rel.getString("url"), "application/octet-stream")
                : open(c, rel.getString("api"), "application/octet-stream");
        h.setInstanceFollowRedirects(false);
        int code = h.getResponseCode();
        for (int hops = 0; code / 100 == 3 && hops < 5; hops++) {
            String loc = h.getHeaderField("Location");
            h.disconnect();
            h = (HttpURLConnection) new URL(loc).openConnection(); // no token on the storage redirect
            h.setInstanceFollowRedirects(false);
            code = h.getResponseCode();
        }
        if (code >= 400) throw new Exception("Download failed (" + code + ")");

        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        int id = pi.createSession(params);
        PackageInstaller.Session s = pi.openSession(id);
        try (InputStream in = h.getInputStream(); OutputStream out = s.openWrite("wingman.apk", 0, -1)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            s.fsync(out);
        }
        Intent cb = new Intent(c, InstallReceiver.class);
        PendingIntent pend = PendingIntent.getBroadcast(c, id, cb,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        s.commit(pend.getIntentSender());
        s.close();
    }

    private static HttpURLConnection open(Context c, String url, String accept) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(60000);
        h.setRequestProperty("Accept", accept);
        h.setRequestProperty("User-Agent", "Wingman-app");
        String token = Prefs.str(c, TOKEN);
        if (!token.isEmpty() && url.startsWith("https://api.github.com/")) {
            h.setRequestProperty("Authorization", "Bearer " + token);
        }
        return h;
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    /** Gets the result of the install; shows Android's confirm screen when needed. */
    public static class InstallReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (status != PackageInstaller.STATUS_SUCCESS) {
                android.widget.Toast.makeText(c, "Update not installed: "
                        + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), android.widget.Toast.LENGTH_LONG).show();
            }
        }
    }
}
