package com.wingman.overlay;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.InputStream;
import java.io.OutputStream;

/** Loading the user's chosen photos small enough to send, and saving the winners to an album. */
public final class BestPhotos {
    public static final String ALBUM = "Wingman best";

    private BestPhotos() {}

    /** Decodes a photo with the right rotation, longest side at most maxSide pixels. */
    public static Bitmap loadScaled(Context c, Uri uri, final int maxSide) throws Exception {
        ContentResolver cr = c.getContentResolver();
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri),
                    new ImageDecoder.OnHeaderDecodedListener() {
                        @Override public void onHeaderDecoded(ImageDecoder d, ImageDecoder.ImageInfo info, ImageDecoder.Source s) {
                            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                            float scale = Math.min(1f, (float) maxSide / Math.max(w, h));
                            d.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
                            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        }
                    });
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = cr.openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        try (InputStream in = cr.openInputStream(uri)) { return BitmapFactory.decodeStream(in, null, o2); }
    }

    /**
     * Copies the picked photos, full quality, into the "Wingman best" album. The best photo is saved
     * last so it is the newest and shows first when the dating app asks you to choose a photo.
     */
    public static int saveInOrder(Context c, java.util.List<Uri> ordered) throws Exception {
        if (Build.VERSION.SDK_INT < 29) throw new Exception("Saving to an album needs Android 10 or newer. Use Share instead.");
        ContentResolver cr = c.getContentResolver();
        int saved = 0;
        long now = System.currentTimeMillis();
        for (int i = ordered.size() - 1; i >= 0; i--) {
            String mime = cr.getType(ordered.get(i));
            if (mime == null || !mime.startsWith("image/")) mime = "image/jpeg";
            String ext = mime.substring(6).replace("jpeg", "jpg");
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "wingman_" + (i + 1) + "_" + now + "." + ext);
            v.put(MediaStore.Images.Media.MIME_TYPE, mime);
            v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + ALBUM);
            v.put(MediaStore.Images.Media.DATE_TAKEN, now + (ordered.size() - i) * 1000L);
            v.put(MediaStore.Images.Media.IS_PENDING, 1);
            Uri out = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (out == null) continue;
            try (InputStream in = cr.openInputStream(ordered.get(i)); OutputStream os = cr.openOutputStream(out)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Images.Media.IS_PENDING, 0);
            cr.update(out, done, null, null);
            saved++;
            Thread.sleep(1100); // distinct "date added" seconds keep the order
        }
        return saved;
    }
}
