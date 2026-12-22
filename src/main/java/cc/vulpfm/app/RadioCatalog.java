package cc.vulpfm.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

/** External entries only. No Fox stream token is read or sent by this class. */
final class RadioCatalog {
    /**
     * 1.43: the stations catalog lives only on public GitHub (foxFM-updates) — no bundled asset
     * and no Cloudflare Worker/domain. The local SharedPreferences copy is just the last good
     * snapshot (offline cache), never a source of truth.
     */
    static final String CATALOG_URL =
            "https://raw.githubusercontent.com/aymana1993-dev/foxFM-updates/main/catalog.json";
    private static final int LIMIT = 96 * 1024;
    private static final int MAX_ENTRIES = 400;
    static final String[] CATEGORY_IDS = {"quran", "nasheed", "news", "sport", "music", "general", "culture", "english"};
    static final int CATEGORY_GENERAL = 5;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static RadioCatalog singleton;
    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Snapshot snapshot;
    private long lastRead = -60_000;
    private boolean fetching;

    static final class Entry {
        final String id, name, nameAr, nameEn;
        final int category;
        final boolean stream;
        final List<String> urls;
        Entry(String id, String name, String nameAr, String nameEn, int category, boolean stream, List<String> urls) {
            this.id = id; this.name = name;
            this.nameAr = nameAr == null ? "" : nameAr;
            this.nameEn = nameEn == null ? "" : nameEn;
            this.category = category; this.stream = stream;
            List<String> clean = new ArrayList<>();
            for (String u : urls) clean.add(Urls.http(u));
            this.urls = Collections.unmodifiableList(clean);
        }
        Entry(String id, String name, int category, boolean stream, List<String> urls) {
            this(id, name, "", "", category, stream, urls);
        }
        /** 1.48: the shown station name follows the app language. */
        String displayName(boolean en) {
            if (en) return nameEn.isEmpty() ? name : nameEn;
            return nameAr.isEmpty() ? name : nameAr;
        }
        JSONObject json(boolean en) throws Exception {
            return new JSONObject().put("id", id).put("name", displayName(en))
                    .put("nameAr", nameAr).put("nameEn", nameEn)
                    .put("category", categoryId(category))
                    .put("kind", stream ? "stream" : "page").put("urls", new JSONArray(urls));
        }
        JSONObject json() throws Exception { return json(false); }
    }
    static final class Snapshot {
        final long revision;
        final List<Entry> entries;
        Snapshot(long revision, List<Entry> entries) {
            this.revision = revision; this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        }
        List<Entry> category(int cat) {
            List<Entry> out = new ArrayList<>();
            for (Entry e : entries) if (e.category == cat) out.add(e);
            return out;
        }
        String json() throws Exception { return json(false); }
        /** 1.48: the cached list is saved per language (name shown in that language). */
        String json(boolean en) throws Exception {
            JSONArray a = new JSONArray();
            for (Entry e : entries) a.put(e.json(en));
            return new JSONObject().put("revision", revision).put("stations", a).toString();
        }
    }
    interface Result { void complete(int status, Snapshot value); }

    static RadioCatalog get(Context c) {
        Context app = c.getApplicationContext();
        if (singleton == null || singleton.ctx != app) singleton = new RadioCatalog(app);
        return singleton;
    }
    private static String cacheKey(boolean en) { return en ? "cache_en" : "cache_ar"; }
    private RadioCatalog(Context c) {
        ctx = c;
        snapshot = new Snapshot(0, Collections.emptyList());
        try {
            android.content.SharedPreferences sp = ctx.getSharedPreferences("fox_catalog", Context.MODE_PRIVATE);
            String raw = sp.getString(cacheKey(Lang.isEn(ctx)), "");
            if (raw.isEmpty()) raw = sp.getString("cache", "");
            if (!raw.isEmpty()) snapshot = parse(raw);
        } catch (Exception ignored) { }
    }
    Snapshot current() { return snapshot; }
    void refresh(Runnable changed) {
        long now = SystemClock.elapsedRealtime();
        if (fetching || now - lastRead < 30_000) return;
        lastRead = now; fetching = true;
        submit((status, fresh) -> {
            fetching = false;
            if (status == 200 && fresh != null) {
                if (fresh.revision > snapshot.revision) accept(fresh);
                changed.run();
            }
        });
    }
    /** Pull-to-refresh: bypasses the 30 s throttle and always reports back so the indicator can stop. */
    void forceRefresh(Runnable done) {
        if (fetching) { if (done != null) done.run(); return; }
        lastRead = SystemClock.elapsedRealtime();
        fetching = true;
        submit((status, fresh) -> {
            fetching = false;
            if (status == 200 && fresh != null && fresh.revision > snapshot.revision) accept(fresh);
            if (done != null) done.run();
        });
    }
    void accept(Snapshot value) {
        if (value.revision < snapshot.revision) return;
        snapshot = value;
        try {
            android.content.SharedPreferences.Editor ed = ctx.getSharedPreferences("fox_catalog", Context.MODE_PRIVATE).edit();
            ed.putString("cache_ar", value.json(false));
            ed.putString("cache_en", value.json(true));
            ed.putString("cache", value.json(Lang.isEn(ctx)));
            ed.apply();
        } catch (Exception ignored) { }
    }
    private void submit(final Result result) {
        IO.execute(() -> {
            HttpsURLConnection c = null;
            int status = 0; Snapshot value = null;
            try {
                c = (HttpsURLConnection)new URL(CATALOG_URL).openConnection();
                c.setRequestMethod("GET"); c.setInstanceFollowRedirects(true); c.setUseCaches(false);
                c.setConnectTimeout(7000); c.setReadTimeout(8000);
                c.setRequestProperty("Accept", "application/json");
                status = c.getResponseCode();
                if (status == 200) try (InputStream in = c.getInputStream()) { value = parse(read(in)); }
            } catch (Exception ignored) { status = 0; }
            finally { if (c != null) c.disconnect(); }
            final int response = status; final Snapshot parsed = value;
            main.post(() -> result.complete(response, parsed));
        });
    }
    private static String read(InputStream in) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[4096]; int n;
            while ((n = in.read(b)) >= 0) {
                if (out.size() + n > LIMIT) throw new IOException();
                out.write(b,0,n);
            }
            return out.toString("UTF-8");
        }
    }
    static boolean validLink(String s) {
        if (s == null) return false;
        s = s.trim();
        if (s.length()>768 || !Urls.isHttp(s) || s.contains("?") || s.contains("#")) return false;
        try {
            URI u = new URI(s);
            String host = u.getHost();
            if (host == null || u.getRawUserInfo() != null) return false;
            host = host.toLowerCase(java.util.Locale.ROOT);
            return host.contains(".") && host.matches("[a-z0-9.-]+") && !host.matches("[0-9.]+")
                    && !host.endsWith(".") && !host.equals("vulpfm.cc") && !host.endsWith(".vulpfm.cc")
                    && !host.matches(".*\\.(local|localhost|internal|test|invalid|example)$");
        } catch (Exception e) { return false; }
    }
    /** Maps a catalog category name to its tab index; unknown values fall under General. */
    static int categoryIndex(String s) {
        if (s != null) for (int i = 0; i < CATEGORY_IDS.length; i++) if (CATEGORY_IDS[i].equals(s)) return i;
        return CATEGORY_GENERAL;
    }
    static int maxEntries() { return MAX_ENTRIES; }
    static String categoryId(int index) {
        return index >= 0 && index < CATEGORY_IDS.length ? CATEGORY_IDS[index] : CATEGORY_IDS[CATEGORY_GENERAL];
    }
    static boolean validName(String s) {
        if (s.trim().isEmpty() || s.length()>80) return false;
        for (int i=0;i<s.length();i++) if (s.charAt(i)<32 || s.charAt(i)==127) return false;
        return true;
    }
    static Snapshot parse(String raw) throws Exception {
        JSONObject d = new JSONObject(raw); long revision = d.getLong("revision");
        JSONArray a = d.getJSONArray("stations");
        if (revision < 0 || a.length() > MAX_ENTRIES) throw new IOException();
        HashSet<String> ids = new HashSet<>(); List<Entry> entries = new ArrayList<>();
        for (int i=0;i<a.length();i++) {
            JSONObject s = a.getJSONObject(i);
            String id = s.getString("id"), name = s.getString("name"), cat = s.getString("category"), kind = s.getString("kind");
            String nameAr = s.optString("nameAr", "").trim();
            String nameEn = s.optString("nameEn", "").trim();
            boolean stream = kind.equals("stream");
            JSONArray urls = s.getJSONArray("urls");
            if (!id.matches("[a-z0-9-]{1,48}") || !ids.add(id) || !validName(name)
                    || (!nameAr.isEmpty() && !validName(nameAr))
                    || (!nameEn.isEmpty() && !validName(nameEn))
                    || (!stream && !kind.equals("page"))
                    || urls.length()<1 || urls.length()>(stream?3:1)) throw new IOException();
            List<String> list = new ArrayList<>();
            for (int j=0;j<urls.length();j++) {
                String u = Urls.http(urls.getString(j));
                if (!validLink(u)) throw new IOException();
                list.add(u);
            }
            entries.add(new Entry(id,name,nameAr,nameEn,categoryIndex(cat),stream,list));
        }
        return new Snapshot(revision,entries);
    }
}
