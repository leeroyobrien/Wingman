package com.wingman.overlay;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

/**
 * Colours. The accent palette steps the hue away from red by Fibonacci numbers of degrees
 * (0, 8, 13, 21, 34, 55): red, scarlet, red-orange, orange, amber, yellow.
 */
public final class Theme {
    private Theme() {}

    public static final int[] FIB = {
            hsv(0), hsv(8), hsv(13), hsv(21), hsv(34), hsv(55)
    };
    public static final int BG = Color.parseColor("#0E0E0E");
    public static final int CARD = Color.parseColor("#1A1A1A");
    public static final int FIELD = Color.parseColor("#262626");
    public static final int TEXT = Color.parseColor("#F2F2F2");
    public static final int MUTED = Color.parseColor("#8C8C8C");

    private static int hsv(float hue) {
        return Color.HSVToColor(new float[]{hue, 0.85f, 0.92f});
    }

    /** Black text on the light (yellow-ish) accents, white on the darker reds. */
    public static int onColor(int c) {
        double lum = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c);
        return lum > 150 ? Color.BLACK : Color.WHITE;
    }

    public static GradientDrawable round(int fill, int radius, int stroke, int strokeW) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        if (strokeW > 0) g.setStroke(strokeW, stroke);
        return g;
    }
}
