package com.kashif.myjlt;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Minimal async image loader with an in-memory cache, sized for a TV. */
final class ImageLoader {
    interface Callback { void onLoaded(Bitmap b); }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE =
            new LruCache<String, Bitmap>((int) Math.min(Runtime.getRuntime().maxMemory() / 5, 64L * 1024 * 1024)) {
                @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
            };

    private ImageLoader() {}

    /** HubSpot images accept ?width=N; ask for a size close to what we draw. */
    static String sized(String url, int width) {
        if (url == null || url.isEmpty()) return url;
        if (url.contains("width=")) return url.replaceAll("width=\\d+", "width=" + width).replaceAll("&height=\\d+", "");
        if (url.contains("/hs-fs/") || url.contains("/hubfs/")) return url + (url.contains("?") ? "&" : "?") + "width=" + width;
        return url;
    }

    static void into(final ImageView v, final String url, final int targetW) {
        v.setTag(url);
        if (url == null || url.isEmpty()) return;
        load(url, targetW, new Callback() {
            public void onLoaded(Bitmap b) {
                if (b != null && url.equals(v.getTag())) {
                    v.setImageBitmap(b);
                    v.setAlpha(0f);
                    v.animate().alpha(1f).setDuration(300).start();
                }
            }
        });
    }

    static Bitmap cached(String url, int targetW) {
        return url == null ? null : CACHE.get(url + "#" + targetW);
    }

    static void load(final String url, final int targetW, final Callback cb) {
        final String key = url + "#" + targetW;
        Bitmap hit = CACHE.get(key);
        if (hit != null) { cb.onLoaded(hit); return; }
        POOL.execute(new Runnable() {
            public void run() {
                Bitmap b = null;
                try {
                    byte[] data = Net.getBytes(sized(url, targetW));
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, o);
                    int sample = 1;
                    while (o.outWidth / (sample * 2) >= targetW) sample *= 2;
                    BitmapFactory.Options o2 = new BitmapFactory.Options();
                    o2.inSampleSize = sample;
                    o2.inPreferredConfig = Bitmap.Config.RGB_565;
                    b = BitmapFactory.decodeByteArray(data, 0, data.length, o2);
                    if (b != null) CACHE.put(key, b);
                } catch (Throwable ignored) {}
                final Bitmap res = b;
                MAIN.post(new Runnable() { public void run() { cb.onLoaded(res); } });
            }
        });
    }
}
