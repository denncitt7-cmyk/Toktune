package com.daniele.toktune;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Caricamento leggero delle copertine con cache in memoria. */
public class Images {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Done { void on(Bitmap b); }

    public static Bitmap decode(String path, int size) {
        if (path == null || path.isEmpty()) return null;
        String key = path + "#" + size;
        Bitmap b = CACHE.get(key);
        if (b != null) return b;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        if (o.outWidth <= 0) return null;
        int s = 1;
        while (o.outWidth / (s * 2) >= size && o.outHeight / (s * 2) >= size) s *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = s;
        b = BitmapFactory.decodeFile(path, o);
        if (b != null) CACHE.put(key, b);
        return b;
    }

    public static void load(final String path, final int size, final Done done) {
        String key = path + "#" + size;
        Bitmap hit = path == null ? null : CACHE.get(key);
        if (hit != null) { done.on(hit); return; }
        POOL.execute(() -> {
            final Bitmap b = decode(path, size);
            MAIN.post(() -> done.on(b));
        });
    }

    public static void into(final ImageView iv, final String path, int size) {
        iv.setTag(path);
        iv.setImageDrawable(null);
        load(path, size, b -> {
            if (path != null && path.equals(iv.getTag())) {
                if (b != null) iv.setImageBitmap(b);
                else { iv.setImageResource(R.drawable.ic_note); }
            }
        });
    }

    /** Versione minuscola dell'immagine: ingrandita dalla ImageView diventa uno sfondo sfocato. */
    public static Bitmap tiny(Bitmap b) {
        if (b == null) return null;
        return Bitmap.createScaledBitmap(b, 18, 18, true);
    }

    /** Colore più vivace della copertina, per tingere lo sfondo come Spotify. */
    public static int vibrant(Bitmap b) {
        if (b == null) return 0xFF3A1D5C;
        Bitmap s = Bitmap.createScaledBitmap(b, 16, 16, true);
        float best = -1; int color = 0xFF3A1D5C;
        float[] hsv = new float[3];
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = s.getPixel(x, y);
            Color.colorToHSV(c, hsv);
            float score = hsv[1] * (1f - Math.abs(hsv[2] - 0.65f));
            if (score > best) { best = score; color = c; }
        }
        Color.colorToHSV(color, hsv);
        hsv[2] = Math.min(hsv[2], 0.55f);
        hsv[1] = Math.min(1f, hsv[1] * 1.1f);
        return Color.HSVToColor(hsv);
    }
}
