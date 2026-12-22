package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Small in-app image loader for live-feed.net team / league / channel logos.
 * No external library: HttpURLConnection + a memory LRU + a size-limited disk cache in cacheDir/logos.
 *
 * 1.36: channel logos on live-feed.net are often SVG (/static/schedule-icons/channels/*.svg), which
 * BitmapFactory cannot decode — they stayed hidden on most channels. SvgDecoder renders those to a
 * bitmap now, the icons17 webp copy is tried for every raster format, and the PNG twin is tried for
 * SVG paths. Every request is retried once without the Referer header if the CDN refuses it.
 *
 * 1.38: the logo cache folder moves to logos_v3 so SVGs drawn with the old (broken) transform order
 * are fetched and rendered again; isLightLogo() tells the channel holder whether the loaded logo is
 * a white/light mark (needs a dark holder) or a dark mark (needs a light holder).
 */
final class LogoLoader {
    // 1.47: a bigger disk cache keeps logos available across days without re-downloading.
    static final long MAX_DISK_BYTES = 32L * 1024 * 1024; // 32 MB
    private static final int MAX_DOWNLOAD_BYTES = 3 * 1024 * 1024;
    private static final String UA = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    private static LruCache<String, Bitmap> memory;
    // 1.47: more parallel fetches; a second small pool warms off-screen logos.
    private static final ExecutorService POOL = Executors.newFixedThreadPool(6);
    private static final ExecutorService PREFETCH = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    // 1.47: one request per URL even when many rows show the same team logo at once.
    private static final Map<String, List<Runnable>> IN_FLIGHT = new HashMap<>();
    // 1.47: remember a URL that just failed so it is not retried on every rebuild.
    private static final Map<String, Long> FAILED_AT = new HashMap<>();
    private static final long FAIL_TTL_MS = 10L * 60 * 1000;
    private static volatile String lastPrefetchJson = "";

    private LogoLoader() {}

    private static synchronized LruCache<String, Bitmap> memoryCache() {
        if (memory == null) {
            int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024L / 6L);
            if (maxKb > 24 * 1024) maxKb = 24 * 1024;
            if (maxKb < 1024) maxKb = 1024;
            memory = new LruCache<String, Bitmap>(maxKb) {
                @Override protected int sizeOf(String key, Bitmap value) {
                    return Math.max(1, value.getByteCount() / 1024);
                }
            };
        }
        return memory;
    }

    static synchronized void clearMemory() {
        if (memory != null) memory.evictAll();
    }

    private static File dir(Context c) {
        // 1.38: new folder so logos drawn with the old SVG transform order are decoded again.
        return new File(c.getCacheDir(), "logos_v3");
    }

    private static String keyFor(String url) {
        try {
            // 1.47: ignore the cache-busting query so a changed ?v= still hits the same cached logo.
            String stable = url == null ? "" : url;
            int q = stable.indexOf('?');
            if (q > 0) stable = stable.substring(0, q);
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(stable.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format(Locale.US, "%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(url.hashCode());
        }
    }

    /** Called on the main thread once the bitmap is shown in the ImageView. */
    interface OnLoaded { void onBitmap(Bitmap bmp); }

    /** Loads url into iv, showing fallback (a TextView with the first letter) until the bitmap arrives. */
    static void load(final ImageView iv, final String url, final View fallback, final int sizeDp) {
        load(iv, url, fallback, sizeDp, null);
    }

    static void load(final ImageView iv, final String url, final View fallback, final int sizeDp,
                     final OnLoaded cb) {
        if (iv == null) return;
        final String u = normalize(url);
        iv.setTag(u);
        if (u.isEmpty()) {
            iv.setImageDrawable(null);
            if (fallback != null) fallback.setVisibility(View.VISIBLE);
            return;
        }
        final Context app = iv.getContext().getApplicationContext();
        final Bitmap cached = memoryCache().get(u);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            if (fallback != null) fallback.setVisibility(View.GONE);
            if (cb != null) cb.onBitmap(cached);
            return;
        }
        final int px = Math.max(24, Ui.dp(app, sizeDp));
        // 1.5.84: show the bundled 64px logo immediately on the calling thread; no network wait.
        try {
            Bitmap instant = loadBundledAsset(app, u, px);
            if (instant != null) {
                memoryCache().put(u, instant);
                iv.setImageBitmap(instant);
                if (fallback != null) fallback.setVisibility(View.GONE);
                if (cb != null) cb.onBitmap(instant);
                return;
            }
        } catch (Throwable ignored) { }
        iv.setImageDrawable(null);
        if (fallback != null) fallback.setVisibility(View.VISIBLE);
        final Runnable deliver = new Runnable() {
            @Override public void run() {
                if (iv.getTag() == null || !u.equals(iv.getTag())) return;
                Bitmap b = memoryCache().get(u);
                if (b == null || b.isRecycled()) return;
                iv.setImageBitmap(b);
                if (fallback != null) fallback.setVisibility(View.GONE);
                if (cb != null) cb.onBitmap(b);
            }
        };
        boolean owner = false;
        synchronized (IN_FLIGHT) {
            List<Runnable> waiters = IN_FLIGHT.get(u);
            if (waiters == null) {
                waiters = new ArrayList<>();
                IN_FLIGHT.put(u, waiters);
                owner = true;
            }
            waiters.add(deliver);
        }
        if (!owner) return;
        POOL.execute(() -> {
            Bitmap bmp = null;
            try { bmp = getOrFetch(app, u, px); } catch (Throwable ignored) { bmp = null; }
            if (bmp != null) memoryCache().put(u, bmp);
            List<Runnable> waiters;
            synchronized (IN_FLIGHT) { waiters = IN_FLIGHT.remove(u); }
            if (waiters != null) {
                for (Runnable r : waiters) MAIN.post(r);
            }
        });
    }

    /** Loads the bundled copy for u; also tries the http/https twin key of the same logo. */
    private static Bitmap loadBundledAsset(Context app, String u, int px) {
        java.util.ArrayList<String> keys = new java.util.ArrayList<>();
        keys.add(keyFor(u));
        if (u.startsWith("https://")) keys.add(keyFor("http://" + u.substring(8)));
        else if (u.startsWith("http://")) keys.add(keyFor("https://" + u.substring(7)));
        for (String akey : keys) {
            String[] assetPaths = {"logo_cache/" + akey + ".webp", "logo_cache/" + akey + ".png", "logo_cache/" + akey + ".svg"};
            for (String ap : assetPaths) {
                try (InputStream in = app.getAssets().open(ap)) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n, total = 0;
                    while ((n = in.read(buf)) >= 0) {
                        total += n;
                        if (total > MAX_DOWNLOAD_BYTES) break;
                        bo.write(buf, 0, n);
                    }
                    Bitmap abmp = decode(bo.toByteArray(), px);
                    if (abmp != null) return abmp;
                } catch (Throwable ignored) { }
            }
        }
        return null;
    }

    /** Reads the cached logo bytes (disk first), otherwise downloads the first working candidate. */
    private static Bitmap getOrFetch(Context app, String u, int px) {
        try {
            File file = new File(dir(app), keyFor(u) + ".img");
            // 1.5.81: bundled assets win over any stale disk copy; show channel/team badges instantly.
            Bitmap bundled = loadBundledAsset(app, u, px);
            if (bundled != null) {
                saveDisk(app, file, encodePng(bundled));
                return bundled;
            }
            byte[] data = null;
            if (file.exists() && file.length() > 0) {
                data = readFile(file, MAX_DOWNLOAD_BYTES);
                if (data != null) {
                    Bitmap bmp = decode(data, px);
                    if (bmp != null) {
                        file.setLastModified(System.currentTimeMillis());
                        return bmp;
                    }
                    data = null;
                }
            }
            // 1.5.76: every schedule logo (leagues, teams, broadcaster channels) is bundled in assets
            // as a small local copy named by the URL hash — shown instantly and offline.
            try {
                String akey = keyFor(u);
                String[] assetPaths = {
                        "logo_cache/" + akey + ".webp",
                        "logo_cache/" + akey + ".png",
                        "logo_cache/" + akey + ".svg"
                };
                for (String ap : assetPaths) {
                    try (InputStream in = app.getAssets().open(ap)) {
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int n, total = 0;
                        while ((n = in.read(buf)) >= 0) {
                            total += n;
                            if (total > MAX_DOWNLOAD_BYTES) break;
                            bo.write(buf, 0, n);
                        }
                        byte[] adata = bo.toByteArray();
                        Bitmap abmp = decode(adata, px);
                        if (abmp != null) {
                            saveDisk(app, file, adata);
                            return abmp;
                        }
                    } catch (Throwable ignored) { }
                }
            } catch (Throwable ignored) { }
            // legacy league asset folder fallback
            if (u.contains("/schedule-icons/leagues/")) {
                String fn = u.substring(u.lastIndexOf('/') + 1);
                int q = fn.indexOf('?');
                if (q >= 0) fn = fn.substring(0, q);
                try (InputStream in = app.getAssets().open("league_logos/" + fn)) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n, total = 0;
                    while ((n = in.read(buf)) >= 0) {
                        total += n;
                        if (total > MAX_DOWNLOAD_BYTES) break;
                        bo.write(buf, 0, n);
                    }
                    byte[] adata = bo.toByteArray();
                    Bitmap abmp = decode(adata, px);
                    if (abmp != null) {
                        saveDisk(app, file, adata);
                        return abmp;
                    }
                } catch (Throwable ignored) { }
            }
            Long failed = null;
            synchronized (FAILED_AT) { failed = FAILED_AT.get(u); }
            if (failed != null && System.currentTimeMillis() - failed < FAIL_TTL_MS) return null;
            for (String candidate : candidates(u)) {
                data = download(candidate);
                if (data == null) continue;
                Bitmap bmp = decode(data, px);
                if (bmp != null) {
                    byte[] stored = data;
                    if (SvgDecoder.looksLikeSvg(data)) stored = encodePng(bmp);
                    saveDisk(app, file, stored != null ? stored : data);
                    synchronized (FAILED_AT) { FAILED_AT.remove(u); }
                    return bmp;
                }
            }
            synchronized (FAILED_AT) { FAILED_AT.put(u, System.currentTimeMillis()); }
        } catch (Throwable ignored) { }
        return null;
    }

    /** 1.47: warm every logo of the cached match schedule in the background (own pool, off the UI). */
    static void prefetchSchedule(Context c) {
        if (c == null) return;
        final Context app = c.getApplicationContext();
        final String json = app.getSharedPreferences("fox_schedule", Context.MODE_PRIVATE)
                .getString("data", "");
        if (json == null || json.isEmpty() || json.equals(lastPrefetchJson)) return;
        lastPrefetchJson = json;
        final int px = Math.max(72, Ui.dp(app, 42));
        new Thread(() -> {
            final LinkedHashSet<String> urls = new LinkedHashSet<>();
            try {
                JSONObject root = new JSONObject(json);
                JSONArray matches = root.optJSONArray("matches");
                if (matches != null) {
                    for (int i = 0; i < matches.length(); i++) {
                        JSONObject m = matches.optJSONObject(i);
                        if (m == null) continue;
                        addUrl(urls, m.optString("homeLogo", ""));
                        addUrl(urls, m.optString("awayLogo", ""));
                        addUrl(urls, m.optString("leagueLogo", ""));
                        JSONArray chs = m.optJSONArray("channels");
                        if (chs != null) {
                            for (int k = 0; k < chs.length(); k++) {
                                JSONObject ch = chs.optJSONObject(k);
                                if (ch != null) addUrl(urls, ch.optString("logo", ""));
                            }
                        }
                    }
                }
            } catch (Throwable ignored) { }
            for (final String u : urls) {
                if (memoryCache().get(u) != null) continue;
                File file = new File(dir(app), keyFor(u) + ".img");
                if (file.isFile() && file.length() > 0) continue;
                boolean owner = false;
                synchronized (IN_FLIGHT) {
                    if (!IN_FLIGHT.containsKey(u)) {
                        IN_FLIGHT.put(u, new ArrayList<>());
                        owner = true;
                    }
                }
                if (!owner) continue;
                PREFETCH.execute(() -> {
                    Bitmap bmp = null;
                    try { bmp = getOrFetch(app, u, px); } catch (Throwable ignored) { bmp = null; }
                    if (bmp != null) memoryCache().put(u, bmp);
                    List<Runnable> waiters;
                    synchronized (IN_FLIGHT) { waiters = IN_FLIGHT.remove(u); }
                    if (waiters != null) {
                        for (Runnable r : waiters) MAIN.post(r);
                    }
                });
            }
        }, "fox-logo-prefetch").start();
    }

    private static void addUrl(LinkedHashSet<String> out, String raw) {
        String u = normalize(raw);
        if (!u.isEmpty()) out.add(u);
    }

    /** True when the visible pixels of a logo are mostly light (a white mark), false for a dark mark.
     *  An empty/transparent bitmap returns true so the caller keeps its dark holder. */
    static boolean isLightLogo(Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) return true;
        int w = bmp.getWidth(), h = bmp.getHeight();
        if (w <= 0 || h <= 0) return true;
        int stepX = Math.max(1, w / 32), stepY = Math.max(1, h / 32);
        double sum = 0;
        int count = 0;
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int px = bmp.getPixel(x, y);
                if (Color.alpha(px) < 40) continue;
                sum += 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px);
                count++;
            }
        }
        if (count == 0) return true;
        return (sum / count) >= 140.0;
    }

    private static String normalize(String url) {
        String u = url == null ? "" : url.trim();
        if (u.startsWith("//")) u = "https:" + u;
        return u;
    }

    /** Primary URL plus the alternates live-feed.net uses: http/https twin, the icons17 webp copy
     *  (the site's own asset() mapping), the same path without its cache-busting query and, for
     *  SVG logos, a .png twin when the server has one. */
    private static List<String> candidates(String url) {
        ArrayList<String> out = new ArrayList<>();
        if (url == null) return out;
        String v = url.trim();
        if (v.isEmpty()) return out;
        out.add(v);
        // 1.5.74: raw.githubusercontent can be slow or blocked on some networks; try global CDN mirrors first.
        try {
            String gh = v;
            if (gh.startsWith("http://")) gh = "https://" + gh.substring(7);
            String prefix = "https://raw.githubusercontent.com/aymana1993-dev/foxFM-updates/main/";
            if (gh.startsWith(prefix)) {
                String tail = gh.substring(prefix.length());
                out.add(0, "https://cdn.jsdelivr.net/gh/aymana1993-dev/foxFM-updates@main/" + tail);
                out.add(1, "https://fastly.jsdelivr.net/gh/aymana1993-dev/foxFM-updates@main/" + tail);
                out.add(2, "https://gcore.jsdelivr.net/gh/aymana1993-dev/foxFM-updates@main/" + tail);
            }
        } catch (Throwable ignored) { }
        if (v.startsWith("https://")) out.add("http://" + v.substring(8));
        else if (v.startsWith("http://")) out.add("https://" + v.substring(7));
        try {
            URL u = new URL(v);
            String path = u.getPath() == null ? "" : u.getPath();
            String query = u.getQuery();
            String suffix = query == null || query.isEmpty() ? "" : "?" + query;
            String bare = u.getProtocol() + "://" + u.getHost() + path;
            boolean svg = path.toLowerCase(Locale.US).endsWith(".svg");
            if (!suffix.isEmpty()) out.add(bare);
            if (path.contains("/static/schedule-icons/")) {
                String stagedBase = (u.getProtocol() + "://" + u.getHost())
                        + path.replace("/static/schedule-icons/", "/static/staging-design/icons17/");
                // The site's asset() adds ".webp" after the original extension for raster formats.
                out.add(stagedBase + ".webp" + suffix);
                out.add(stagedBase + ".webp");
                if (svg) {
                    out.add(stagedBase + ".png.webp");
                    out.add(stagedBase + ".png.webp" + suffix);
                    // Some SVG-only entries were rasterised as plain PNG on the same path.
                    String pngBare = (u.getProtocol() + "://" + u.getHost())
                            + path.substring(0, path.length() - 4) + ".png";
                    out.add(pngBare + suffix);
                    out.add(pngBare);
                }
            }
        } catch (Throwable ignored) { }
        ArrayList<String> uniq = new ArrayList<>();
        for (String c : out) if (c != null && !c.isEmpty() && !uniq.contains(c)) uniq.add(c);
        return uniq;
    }

    private static byte[] download(String urlStr) {
        byte[] first = downloadOnce(urlStr, true);
        if (first != null) return first;
        // Some hotlink rules reject a foreign Referer; retry plainly before giving up.
        return downloadOnce(urlStr, false);
    }

    private static byte[] downloadOnce(String urlStr, boolean referer) {
        HttpURLConnection c = null;
        try {
            URL url = new URL(urlStr);
            if (!"https".equalsIgnoreCase(url.getProtocol()) && !"http".equalsIgnoreCase(url.getProtocol())) return null;
            c = (HttpURLConnection) url.openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(3500);
            c.setReadTimeout(6500);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8");
            c.setRequestProperty("Accept-Language", "ar,en-US;q=0.9,en;q=0.8");
            if (referer) {
                c.setRequestProperty("Referer", "https://live-feed.net/tv-guide");
                c.setRequestProperty("Origin", "https://live-feed.net");
            }
            int code = c.getResponseCode();
            if (code != 200) return null;
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n, total = 0;
                while ((n = in.read(buf)) >= 0) {
                    total += n;
                    if (total > MAX_DOWNLOAD_BYTES) return null;
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            }
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static byte[] encodePng(Bitmap bmp) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            return out.toByteArray();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void saveDisk(Context app, File file, byte[] data) {
        if (data == null || data.length == 0) return;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            File tmp = new File(file.getAbsolutePath() + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(data);
                fos.flush();
            }
            if (file.exists()) file.delete();
            if (!tmp.renameTo(file)) tmp.delete();
            trimDisk(app, MAX_DISK_BYTES);
        } catch (Throwable ignored) { }
    }

    private static byte[] readFile(File file, int max) {
        try (FileInputStream in = new FileInputStream(file)) {
            long len = file.length();
            if (len <= 0 || len > max) return null;
            byte[] data = new byte[(int) len];
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
            return off == data.length ? data : null;
        } catch (Throwable ignored) { return null; }
    }

    private static Bitmap decode(byte[] data, int targetPx) {
        if (data == null || data.length == 0) return null;
        if (SvgDecoder.looksLikeSvg(data)) {
            Bitmap svg = SvgDecoder.render(data, targetPx);
            if (svg != null) return svg;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        int w = bounds.outWidth, h = bounds.outHeight;
        if (w <= 0 || h <= 0) return null;
        int sample = 1;
        while ((w / sample) > targetPx * 2 && (h / sample) > targetPx * 2 && sample < 8) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try {
            return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Deletes the oldest cached logo files until the folder is within maxBytes. Returns freed bytes. */
    static long trimDisk(Context c, long maxBytes) {
        File folder = dir(c.getApplicationContext());
        File[] files = folder.isDirectory() ? folder.listFiles() : null;
        if (files == null || files.length == 0) return 0;
        long total = 0;
        for (File f : files) if (f.isFile()) total += f.length();
        if (total <= maxBytes) return 0;
        Arrays.sort(files, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        long freed = 0;
        for (File f : files) {
            if (total <= maxBytes) break;
            if (!f.isFile()) continue;
            long len = f.length();
            if (f.delete()) {
                total -= len;
                freed += len;
            }
        }
        return freed;
    }

    static long diskSize(Context c) {
        return CacheCleaner.sizeOf(dir(c.getApplicationContext()));
    }
}
