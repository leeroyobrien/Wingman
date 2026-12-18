package com.wingman.overlay;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Keeps a plain-text log of every tip, so the user can share it back to Claude chat. */
public final class TipLog {
    private TipLog() {}

    private static File file(Context c) { return new File(c.getFilesDir(), "tips.txt"); }

    public static synchronized void add(Context c, String entry) {
        String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        try (FileOutputStream out = new FileOutputStream(file(c), true)) {
            out.write(("=== " + stamp + " ===\n" + entry.trim() + "\n\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    public static synchronized String read(Context c) {
        try {
            File f = file(c);
            if (!f.exists()) return "";
            return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    public static synchronized void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        file(c).delete();
    }

    // ---- swipe log: what profiles the user liked or passed on ----

    private static File swipes(Context c) { return new File(c.getFilesDir(), "swipes.txt"); }

    public static synchronized void addSwipe(Context c, boolean liked, String person) {
        try (FileOutputStream out = new FileOutputStream(swipes(c), true)) {
            String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            String line = (liked ? "LIKED: " : "PASSED: ") + "[" + day + "] " + person.replace('\n', ' ').trim() + "\n";
            out.write(line.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    public static synchronized String readSwipes(Context c) {
        try {
            File f = swipes(c);
            return f.exists() ? new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : "";
        } catch (Exception e) {
            return "";
        }
    }

    public static synchronized int swipeCount(Context c) {
        String s = readSwipes(c).trim();
        return s.isEmpty() ? 0 : s.split("\n").length;
    }

    /** checks, chats, liked, passed, desperate, flags from the last weekStats() call. */
    public static int[] lastNumbers = new int[6];

    /** A short summary of the last 7 days for the main screen. */
    public static synchronized String weekStats(Context c) {
        java.util.Set<String> days = new java.util.HashSet<>();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        long now = System.currentTimeMillis();
        for (int i = 0; i < 7; i++) days.add(f.format(new Date(now - i * 86400000L)));
        int checks = 0, chats = 0, desperate = 0, flags = 0, liked = 0, passed = 0;
        boolean inWeek = false;
        for (String l : read(c).split("\n")) {
            if (l.startsWith("=== ")) {
                inWeek = l.length() >= 14 && days.contains(l.substring(4, 14));
                if (inWeek) checks++;
            } else if (inWeek) {
                if (l.startsWith("Screen: chat")) chats++;
                else if (l.startsWith("Desperate flag:")) desperate++;
                else if (l.startsWith("Red flags:")) flags++;
            }
        }
        for (String l : readSwipes(c).split("\n")) {
            int a = l.indexOf('['), b = l.indexOf(']');
            if (a < 0 || b < a || !days.contains(l.substring(a + 1, b))) continue;
            if (l.startsWith("LIKED")) liked++; else if (l.startsWith("PASSED")) passed++;
        }
        lastNumbers = new int[]{checks, chats, liked, passed, desperate, flags};
        long mins = Prefs.usedToday(c) / 60000L;
        int lim = Prefs.limitMinutes(c);
        return "Last 7 days: " + checks + " screens checked (" + chats + " chats), "
                + liked + " liked / " + passed + " passed, "
                + desperate + " desperate warnings, " + flags + " scam warnings.\n"
                + "Today: " + mins + (lim > 0 ? " of " + lim : "") + " minutes used.";
    }

    public static synchronized void clearSwipes(Context c) {
        //noinspection ResultOfMethodCallIgnored
        swipes(c).delete();
    }
}
