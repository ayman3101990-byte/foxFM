package cc.vulpfm.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * 1.44: channel guide (EPG) with per-language cache.
 *
 * Sources:
 *  - beIN official EPG page endpoint (same one FoxFM 1.6.1 uses):
 *      EN: /en/epg-ajax-template/...&language=EN...&postid=25356
 *      AR: /ar/epg-ajax-template/...&language=AR...&postid=25344
 *    Covers Fox FM 1-9 (= beIN SPORTS 1-9), Fox FM Xtra 1-3, Fox FM EN 1-2,
 *    Fox FM FR 1-2 and Fox FM Alkass 5-8. The page offers 4 days.
 *  - StarzPlay 1-2 (= STARZPLAY Sports 1-2, formerly Abu Dhabi Sports 1-2):
 *    epgshare01 AE1 XMLTV (en / ar channel ids).
 *  - Daily aggregated JSON in GitHub (epg.json, built by epg_build.py in
 *    aymana1993-dev/foxFM-updates). 1.44 schema: {"langs": {"ar": {...days...},
 *    "en": {...days...}}}; the older schema {"days": {...}} is still read as English.
 *
 * Language: the app language decides which guide is fetched and shown; each
 * language has its own cache, so switching the language reloads its guide.
 * All links stay http (owner rule); https is only a fallback when http fails.
 */
final class EpgClient {
    static final String API_HTTP_EN =
            "http://www.bein.com/en/epg-ajax-template/?action=epg_fetch&category=sports&serviceidentity=bein.net"
                    + "&offset=0&mins=00&cdate=%s&language=EN&postid=25356&loadindex=0";
    private static final String API_HTTPS_EN =
            "https://www.bein.com/en/epg-ajax-template/?action=epg_fetch&category=sports&serviceidentity=bein.net"
                    + "&offset=0&mins=00&cdate=%s&language=EN&postid=25356&loadindex=0";
    static final String API_HTTP_AR =
            "http://www.bein.com/ar/epg-ajax-template/?action=epg_fetch&category=sports&serviceidentity=bein.net"
                    + "&offset=0&mins=00&cdate=%s&language=AR&postid=25344&loadindex=0";
    private static final String API_HTTPS_AR =
            "https://www.bein.com/ar/epg-ajax-template/?action=epg_fetch&category=sports&serviceidentity=bein.net"
                    + "&offset=0&mins=00&cdate=%s&language=AR&postid=25344&loadindex=0";
    static final String SRC_ZONE = "GMT+03:00";
    // 1.44: the guide sources offer 4 days (the last/5th day was removed).
    static final int DAYS = 4;
    // 1.47: v5 — drops any v4 cache whose Arabic guide kept English titles.
    // 1.59: v6 — adds the platform-channel guide (epg-platforms.json: Shasha/Thmanyah/Shahid).
    static final String CACHE_SCHEMA = "v6";

    static final String GITHUB_GUIDE_URL =
            "https://raw.githubusercontent.com/aymana1993-dev/foxFM-updates/main/epg.json";
    private static final String GITHUB_GUIDE_URL_HTTP =
            "http://raw.githubusercontent.com/aymana1993-dev/foxFM-updates/main/epg.json";
    /** 1.5.60: guide for Shasha 1-2, Thmanyah 1-3 and Shahid 1-2, built from schedule.json. */
    static final String GITHUB_PLATFORMS_URL =
            "https://raw.githubusercontent.com/aymana1993-dev/foxFM-updates/main/epg-platforms.json";
    private static final String GITHUB_PLATFORMS_URL_HTTP =
            "http://raw.githubusercontent.com/aymana1993-dev/foxFM-updates/main/epg-platforms.json";

    // StarzPlay 1-2 via epgshare01 AE1 XMLTV (https only; it redirects http to https).
    private static final String AE1_XML_GZ = "https://epgshare01.online/epgshare01/epg_ripper_AE1.xml.gz";

    private static final Pattern ITEM = Pattern.compile(
            "<li live='(\\d)'[^>]*?data-img='([^']*)'[^>]*?category='([^']*)'[^>]*>.*?"
                    + "<p class=title>(.*?)</p>.*?data-start='([^']*)'[^>]*?data-end='([^']*)'",
            Pattern.DOTALL);
    private static final Pattern PROG_START = Pattern.compile(
            "^\\s*<programme[^>]*?start=\"(\\d{14})\\s+([+-]\\d{4})\"[^>]*?stop=\"(\\d{14})\\s+([+-]\\d{4})\"[^>]*?channel=\"([^\"]*)\"",
            Pattern.DOTALL);
    private static final Pattern PROG_TITLE = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.DOTALL);
    private static final Pattern PROG_CAT = Pattern.compile("<category[^>]*>(.*?)</category>", Pattern.DOTALL);
    private static final Pattern PROG_STOP = Pattern.compile("stop=\"(\\d{14})\\s+([+-]\\d{4})\"");
    private static final Pattern TAGS = Pattern.compile("<[^>]+>");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final String UA = "Mozilla/5.0 (Linux; Android) FoXFM";

    private static final Set<String> active = new HashSet<>();
    private static final Map<String, List<Runnable>> callbacks = new HashMap<>();
    private static final Map<String, Long> lastAttempt = new HashMap<>();
    private static final Map<String, String> lastAttemptKey = new HashMap<>();

    private EpgClient() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("fox_epg", Context.MODE_PRIVATE);
    }

    /** Current guide language: "ar" when the app is Arabic, "en" when English. */
    static String lang(Context c) {
        return Lang.isEn(c) ? "en" : "ar";
    }

    static SimpleDateFormat fmt(String pattern, TimeZone zone) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.US);
        f.setTimeZone(zone);
        f.setLenient(true);
        return f;
    }

    /** Device-local date for offset days from today (yyyy-MM-dd). */
    static String date(int offset) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, offset);
        return fmt("yyyy-MM-dd", TimeZone.getDefault()).format(cal.getTime());
    }

    private static String key(Context c, String lang) {
        return date(0) + "/" + TimeZone.getDefault().getID() + "/" + CACHE_SCHEMA + "/" + lang;
    }

    static boolean isFetching() { return !active.isEmpty(); }

    static boolean isFetching(String lang) { return active.contains(lang); }

    /** 1.43 stale-while-revalidate: return the last good guide even if it is from an earlier day. */
    static String cached(Context c, String lang) {
        return prefs(c).getString("data_" + lang, null);
    }

    static String cached(Context c) {
        return cached(c, lang(c));
    }

    private static boolean cacheFresh(Context c, String lang) {
        return key(c, lang).equals(prefs(c).getString("key_" + lang, ""));
    }

    static void refresh(Context context, Runnable done) {
        refresh(context, lang(context), done);
    }

    static void refresh(Context context, String lang, Runnable done) {
        Context app = context.getApplicationContext();
        String key = key(app, lang);
        if (active.contains(lang)) {
            if (done != null && !callbacks.get(lang).contains(done)) callbacks.get(lang).add(done);
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        Long last = lastAttempt.get(lang);
        if (cacheFresh(app, lang) || (key.equals(lastAttemptKey.get(lang)) && last != null && now - last < 5 * 60_000L)) return;
        startFetch(app, lang, key, done);
    }

    static void forceRefresh(Context context, Runnable done) {
        forceRefresh(context, lang(context), done);
    }

    static void forceRefresh(Context context, String lang, Runnable done) {
        Context app = context.getApplicationContext();
        String key = key(app, lang);
        if (active.contains(lang)) {
            if (done != null && !callbacks.get(lang).contains(done)) callbacks.get(lang).add(done);
            return;
        }
        // Never drop the cached guide before the new fetch succeeds (stale-while-revalidate).
        lastAttemptKey.put(lang, "");
        lastAttempt.put(lang, 0L);
        startFetch(app, lang, key, done);
    }

    private static void startFetch(Context app, final String lang, final String key, Runnable done) {
        lastAttemptKey.put(lang, key);
        lastAttempt.put(lang, android.os.SystemClock.elapsedRealtime());
        active.add(lang);
        List<Runnable> list = callbacks.get(lang);
        if (list == null) { list = new ArrayList<>(); callbacks.put(lang, list); }
        if (done != null) list.add(done);
        new Thread(() -> {
            String data = null;
            try { data = load(app, lang); } catch (Throwable ignored) { data = null; }
            if (data != null) prefs(app).edit().putString("key_" + lang, key).putString("data_" + lang, data).apply();
            new Handler(Looper.getMainLooper()).post(() -> {
                active.remove(lang);
                List<Runnable> waiting = callbacks.remove(lang);
                if (waiting != null) {
                    for (Runnable callback : new ArrayList<>(waiting)) {
                        try { callback.run(); } catch (Exception ignored) { }
                    }
                }
            });
        }, "fox-epg-" + lang).start();
    }

    // ---------------------------------------------------------------- channel mapping

    /** Tooltip / logo-file based normalisation copied in spirit from FoxFM 1.6.1 MatchSchedule.channelName(). */
    static String channelFromImage(String dataImg) {
        if (dataImg == null) return "";
        String raw = dataImg.trim();
        int q = raw.indexOf('?');
        if (q >= 0) raw = raw.substring(0, q);
        int slash = raw.lastIndexOf('/');
        String file = (slash >= 0 ? raw.substring(slash + 1) : raw).toUpperCase(Locale.ROOT);
        int dot = file.lastIndexOf('.');
        if (dot > 0) file = file.substring(0, dot);
        if (file.contains("NEWS")) return "";
        Matcher m = Pattern.compile("ALKASS_?(\\d+)").matcher(file);
        if (m.find()) return "Alkass " + m.group(1);
        m = Pattern.compile("MAX_?(\\d+)").matcher(file);
        if (m.find()) return "beIN MAX " + m.group(1);
        m = Pattern.compile("XTRA_?(?:DIGITAL_)?0?(\\d+)").matcher(file);
        if (m.find()) return "beIN XTRA " + m.group(1);
        if (file.contains("ENGLISH")) {
            m = Pattern.compile("(?:SPORTS?_?)?(\\d)\\d?").matcher(file);
            if (m.find()) return "beIN " + m.group(1) + " English";
        }
        if (file.contains("FRENCH")) {
            m = Pattern.compile("(?:SPORTS?_?)?(\\d)\\d?").matcher(file);
            if (m.find()) return "beIN " + m.group(1) + " French";
        }
        if (file.contains("FTA")) return "beIN SPORTS FTA";
        if (file.startsWith("4K")) return "beIN 4K";
        m = Pattern.compile("SPORTS?_?(\\d)\\d?").matcher(file);
        if (m.find()) return "beIN SPORTS " + m.group(1);
        m = Pattern.compile("BEIN_?([1-9])\\b").matcher(file);
        if (m.find()) return "beIN " + m.group(1);
        return "beIN";
    }

    /** Maps one of the app's 33 channel names to the guide channel key. */
    static String guideKeyForChannel(String channelName) {
        if (channelName == null) return null;
        String n = channelName.trim();
        Matcher m;
        if (n.matches("FoX FM [1-9]")) {
            return n.replace("FoX FM ", "beIN SPORTS ");
        }
        m = Pattern.compile("FoX FM Alkass (\\d+)").matcher(n);
        if (m.find()) return "Alkass " + m.group(1);
        m = Pattern.compile("FoX FM Xtra (\\d+)").matcher(n);
        if (m.find()) return "beIN XTRA " + m.group(1);
        // 1.44: StarzPlay 1-2 = STARZPLAY Sports 1-2 (formerly Abu Dhabi Sports 1-2).
        m = Pattern.compile("FoX FM StarzPlay (\\d+)").matcher(n);
        if (m.find()) {
            String num = m.group(1);
            if ("1".equals(num) || "2".equals(num)) return "STARZPLAY Sports " + num;
        }
        // 1.5.60: Shasha 1-2, Thmanyah 1-3 and Shahid 1-2 have no public EPG feed;
        // their guide comes from epg-platforms.json (built from schedule.json) and uses
        // the app channel name itself as the guide key.
        if (n.matches("FoX FM Shasha [12]")) return n;
        if (n.matches("FoX FM Thmanyah [1-3]")) return n;
        if (n.matches("FoX FM Shahid [12]")) return n;
        // Live 1-4 (24/7 live streams) stay out of the guide.
        return null;
    }

    /** 1.5.60: guide keys served only by epg-platforms.json. */
    private static Set<String> platformKeys() {
        Set<String> keys = new LinkedHashSet<>();
        for (String name : Channels.NAMES) {
            if (name.matches("FoX FM (Shasha [12]|Thmanyah [1-3]|Shahid [12])")) keys.add(name);
        }
        return keys;
    }

    /** 1.46: approved EPG channel names — exactly the app channel name:
     *  Fox FM 1..9 = beIN SPORTS 1..9, Fox FM StarzPlay 1/2, Fox FM Alkass 5..8,
     *  Fox FM Xtra 1..3, Fox FM EN 1/2 and Fox FM FR 1/2. Live 1-4 have no guide. */
    static String epgDisplayName(String channelName) {
        return channelName == null ? "" : channelName;
    }

    /** True when the channel has a guide source. */
    static boolean hasSource(String channelName) {
        return guideKeyForChannel(channelName) != null;
    }

    static Set<String> targetKeys() {
        Set<String> keys = new LinkedHashSet<>();
        for (String name : Channels.NAMES) {
            String k = guideKeyForChannel(name);
            if (k != null) keys.add(k);
        }
        return keys;
    }

    /** Days map from a stored guide JSON for the given app language (or null). */
    static JSONObject daysOf(String json, boolean en) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            return daysOf(new JSONObject(json), en);
        } catch (Exception e) {
            return null;
        }
    }

    /** 1.47: same, from an already parsed root — so callers translate the very object they store. */
    static JSONObject daysOf(JSONObject root, boolean en) {
        if (root == null) return null;
        JSONObject langs = root.optJSONObject("langs");
        if (langs != null) {
            // 1.45: never show the English days when Arabic was requested — the caller
            // then falls back to fetching the Arabic guide directly.
            JSONObject d = langs.optJSONObject(en ? "en" : "ar");
            if (d != null && d.length() > 0) return d;
            return null;
        }
        // 1.43 schema: only English days.
        if (!en) return null;
        JSONObject days = root.optJSONObject("days");
        return days != null && days.length() > 0 ? days : null;
    }

    /** 1.47: text for display — Arabic guide never shows a Latin title, even from an old cache. */
    static String displayText(String s, boolean en) {
        if (s == null) return "";
        if (en || !EpgAr.hasLatin(s)) return s;
        return EpgAr.translate(s);
    }

    // ---------------------------------------------------------------- fetch / parse

    private static String load(Context app, String lang) throws Exception {
        // 1) Daily JSON aggregated in GitHub (language-specific when present).
        String remote = "";
        try { remote = download(GITHUB_GUIDE_URL); } catch (Exception ignored) { }
        if (remote == null || remote.trim().isEmpty()) {
            try { remote = download(GITHUB_GUIDE_URL_HTTP); } catch (Exception ignored) { }
        }
        if (remote != null && !remote.trim().isEmpty()) {
            try {
                JSONObject root = new JSONObject(remote);
                // 1.47 fix: daysOf(JSONObject) returns the ar map inside THIS root, so the
                // translation below lands in the object that is stored and shown.
                // (1.46 re-parsed the JSON in daysOf(String) and translated a throwaway copy.)
                JSONObject days = daysOf(root, "en".equals(lang));
                if (days != null && days.length() > 0) {
                    if ("ar".equals(lang)) arabizeDays(days);
                    // 1.5.60: merge the platform-channel guide (Shasha/Thmanyah/Shahid) into the days map.
                    try { mergePlatforms(app, lang, days); } catch (Throwable ignored) { }
                    JSONObject out = new JSONObject();
                    out.put("fetchedAt", System.currentTimeMillis());
                    out.put("lang", lang);
                    JSONObject langs = root.optJSONObject("langs");
                    out.put("langs", langs != null ? langs : wrapOld(root.optJSONObject("days")));
                    return out.toString();
                }
            } catch (Exception ignored) { }
        }
        // 2) Direct fetch in the app language.
        cleanOldPages(app, lang);
        final Set<String> wanted = targetKeys();
        final List<String> dates = new ArrayList<>();
        for (int i = 0; i < DAYS; i++) dates.add(date(i));
        final JSONObject days = new JSONObject();
        ExecutorService pool = Executors.newFixedThreadPool(DAYS);
        List<Future<List<JSONObject>>> futures = new ArrayList<>();
        for (final String d : dates) {
            futures.add(pool.submit(() -> parseDay(fetchPage(app, d, lang), d, wanted, lang)));
        }
        try {
            for (int i = 0; i < futures.size(); i++) {
                try {
                    List<JSONObject> items = futures.get(i).get(30, TimeUnit.SECONDS);
                    if (items != null) {
                        JSONArray arr = new JSONArray();
                        for (JSONObject o : items) arr.put(o);
                        JSONObject day = new JSONObject();
                        day.put("date", dates.get(i));
                        day.put("items", arr);
                        days.put(dates.get(i), day);
                    }
                } catch (Exception ignored) { }
            }
        } finally {
            pool.shutdownNow();
        }
        // 3) StarzPlay 1-2 from epgshare01 AE1 XMLTV, merged into the same days.
        try { mergeStarzPlay(app, lang, dates, days); } catch (Throwable ignored) { }
        // 4) 1.5.60: platform channels (Shasha/Thmanyah/Shahid) from epg-platforms.json.
        try { mergePlatforms(app, lang, days); } catch (Throwable ignored) { }

        boolean any = false;
        java.util.Iterator<String> dayKeys = days.keys();
        while (dayKeys.hasNext()) {
            JSONObject d = days.optJSONObject(dayKeys.next());
            if (d != null && d.optJSONArray("items") != null && d.optJSONArray("items").length() > 0) { any = true; break; }
        }
        if (!any) return null;
        JSONObject root = new JSONObject();
        root.put("fetchedAt", System.currentTimeMillis());
        root.put("lang", lang);
        root.put("zone", TimeZone.getDefault().getID());
        root.put("sourceZone", SRC_ZONE);
        JSONObject langs = new JSONObject();
        langs.put(lang, days);
        root.put("langs", langs);
        return root.toString();
    }

    /**
     * 1.5.60: merges epg-platforms.json (built daily by a GitHub workflow from schedule.json)
     * into the given days map for one language. Only the platform channels' items
     * (Shasha 1-2, Thmanyah 1-3, Shahid 1-2) are taken; existing guide rows are kept,
     * duplicates by channel+start are skipped. Failure leaves the days map untouched.
     */
    private static void mergePlatforms(Context app, String lang, JSONObject days) {
        if (days == null) return;
        String remote = "";
        try { remote = download(GITHUB_PLATFORMS_URL); } catch (Exception ignored) { }
        if (remote == null || remote.trim().isEmpty()) {
            try { remote = download(GITHUB_PLATFORMS_URL_HTTP); } catch (Exception ignored) { }
        }
        if (remote == null || remote.trim().isEmpty()) return;
        try {
            JSONObject root = new JSONObject(remote);
            JSONObject langs = root.optJSONObject("langs");
            JSONObject src = langs == null ? null : langs.optJSONObject(lang);
            if (src == null) return;
            Set<String> wanted = platformKeys();
            java.util.Iterator<String> dates = src.keys();
            while (dates.hasNext()) {
                String date = dates.next();
                JSONObject sd = src.optJSONObject(date);
                if (sd == null) continue;
                JSONArray arr = sd.optJSONArray("items");
                if (arr == null || arr.length() == 0) continue;
                JSONObject day = days.optJSONObject(date);
                if (day == null) {
                    day = new JSONObject();
                    day.put("date", date);
                    day.put("items", new JSONArray());
                    days.put(date, day);
                }
                JSONArray out = day.optJSONArray("items");
                if (out == null) {
                    out = new JSONArray();
                    day.put("items", out);
                }
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String ch = o.optString("channel", "");
                    if (!wanted.contains(ch)) continue;
                    boolean dup = false;
                    for (int j = 0; j < out.length(); j++) {
                        JSONObject x = out.optJSONObject(j);
                        if (x == null) continue;
                        if (ch.equals(x.optString("channel")) && x.optLong("start") == o.optLong("start")) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) out.put(o);
                }
            }
        } catch (Exception ignored) { }
    }

    /** 1.45: makes sure an Arabic days map really has Arabic titles (older epg.json or
     *  untranslated StarzPlay rows included), leaving already-Arabic text untouched. */
    private static void arabizeDays(JSONObject days) {
        if (days == null) return;
        java.util.Iterator<String> it = days.keys();
        while (it.hasNext()) {
            Object day = days.opt(it.next());
            if (!(day instanceof JSONObject)) continue;
            JSONArray arr = ((JSONObject) day).optJSONArray("items");
            if (arr == null) continue;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String title = EpgAr.translate(o.optString("title", ""));
                String category = EpgAr.translate(o.optString("category", ""));
                try {
                    o.put("title", title);
                    if (!category.isEmpty()) o.put("category", category);
                } catch (Exception ignored) { }
            }
        }
    }

    private static JSONObject wrapOld(JSONObject days) {
        JSONObject langs = new JSONObject();
        try { langs.put("en", days == null ? new JSONObject() : days); } catch (Exception ignored) { }
        return langs;
    }

    private static void cleanOldPages(Context app, String lang) {
        try {
            File dir = new File(app.getCacheDir(), "bein-guide-" + lang);
            if (!dir.isDirectory()) return;
            long now = System.currentTimeMillis();
            File[] files = dir.listFiles();
            if (files == null) return;
            for (File f : files) {
                if (now - f.lastModified() > 48L * 60 * 60 * 1000) f.delete();
            }
        } catch (Exception ignored) { }
    }

    private static File pageFile(Context app, String date, String lang) {
        return new File(new File(app.getCacheDir(), "bein-guide-" + lang), date + ".html");
    }

    private static String fetchPage(Context app, String date, String lang) {
        File f = pageFile(app, date, lang);
        if (f.isFile() && System.currentTimeMillis() - f.lastModified() < 48L * 60 * 60 * 1000) {
            try { return readFile(f); } catch (Exception ignored) { }
        }
        boolean ar = "ar".equals(lang);
        String html = null;
        String httpUrl = String.format(Locale.US, ar ? API_HTTP_AR : API_HTTP_EN, date);
        try { html = download(httpUrl); } catch (Exception ignored) { }
        if (html == null || html.trim().isEmpty()) {
            try {
                html = download(String.format(Locale.US, ar ? API_HTTPS_AR : API_HTTPS_EN, date));
            } catch (Exception ignored) { }
        }
        if (html != null && !html.trim().isEmpty()) {
            try {
                File dir = f.getParentFile();
                if (dir != null && !dir.exists()) dir.mkdirs();
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(html.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception ignored) { }
            return html;
        }
        if (f.isFile()) {
            try { return readFile(f); } catch (Exception ignored) { }
        }
        return "";
    }

    private static String download(String urlStr) throws Exception {
        HttpURLConnection c = null;
        try {
            URL url = new URL(urlStr);
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*");
            int code = c.getResponseCode();
            if (code < 200 || code >= 400) return "";
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
                byte[] b = new byte[16384];
                int n;
                while ((n = in.read(b)) > 0) buf.write(b, 0, n);
                return buf.toString("UTF-8");
            }
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String readFile(File f) throws Exception {
        try (FileInputStream in = new FileInputStream(f); ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            return buf.toString("UTF-8");
        }
    }

    private static List<JSONObject> parseDay(String html, String date, Set<String> wanted, String lang) {
        List<JSONObject> items = new ArrayList<>();
        SimpleDateFormat src = fmt("yyyy-MM-dd HH:mm:ss", TimeZone.getTimeZone(SRC_ZONE));
        if (html == null || html.isEmpty()) return items;
        Matcher m = ITEM.matcher(html);
        int guard = 0;
        while (m.find() && guard++ < 5000) {
            try {
                String channel = channelFromImage(m.group(2));
                if (channel.isEmpty() || !wanted.contains(channel)) continue;
                String title = cleanText(m.group(4));
                if (title.isEmpty()) continue;
                Date start = src.parse(m.group(5).trim());
                Date end = src.parse(m.group(6).trim());
                if (start == null || end == null) continue;
                String category = cleanText(m.group(3));
                // 1.45: the Arabic beIN endpoint still sends English match/team names.
                if ("ar".equals(lang)) {
                    title = EpgAr.translate(title);
                    category = EpgAr.translate(category);
                }
                JSONObject o = new JSONObject();
                o.put("channel", channel);
                o.put("title", title);
                o.put("live", "1".equals(m.group(1)));
                o.put("category", category);
                o.put("start", start.getTime());
                o.put("end", end.getTime());
                items.add(o);
            } catch (Exception ignored) { }
        }
        return items;
    }

    // ---------------------------------------------------------------- StarzPlay via epgshare01 XMLTV

    private static void mergeStarzPlay(Context app, String lang, List<String> dates, JSONObject days) {
        boolean ar = "ar".equals(lang);
        Map<String, String> idToKey = new HashMap<>();
        // English channel ids (used for English, and as fallback for Arabic).
        idToKey.put("en:.STARZPLAY.Sports.1.ae", "STARZPLAY Sports 1");
        idToKey.put("en:.STARZPLAY.Sports.2.ae", "STARZPLAY Sports 2");
        if (ar) {
            // Arabic feed of the same channels: Abu Dhabi Sports 1/2 / STARZPLAY Sports 1.
            idToKey.put("ar:.1.أبوظبي.الرياضية.ae", "STARZPLAY Sports 1");
            idToKey.put("ar:.2.أبوظبي.الرياضية.ae", "STARZPLAY Sports 2");
            idToKey.put("ar:.ستارز.بلاي.سبورتس.1.ae", "STARZPLAY Sports 1");
        }
        Set<String> wantedDates = new HashSet<>(dates);
        Map<String, List<JSONObject>> found = new HashMap<>();
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(AE1_XML_GZ).openConnection();
            try {
                c.setConnectTimeout(15000);
                c.setReadTimeout(60000);
                c.setInstanceFollowRedirects(true);
                c.setRequestProperty("User-Agent", UA);
                if (c.getResponseCode() != 200) return;
                SimpleDateFormat sx = new SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US);
                sx.setLenient(true);
                try (InputStream in = new GZIPInputStream(c.getInputStream());
                     Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    StringBuilder buf = new StringBuilder();
                    char[] chunk = new char[8192];
                    int n;
                    String dateZone = TimeZone.getDefault().getID();
                    while ((n = r.read(chunk)) > 0) {
                        buf.append(chunk, 0, n);
                        int pos = 0;
                        while (true) {
                            int start = buf.indexOf("<programme", pos);
                            if (start < 0) break;
                            int end = buf.indexOf("</programme>", start);
                            if (end < 0) break;
                            String block = buf.substring(start, end + 12);
                            pos = end + 12;
                            JSONObject o = parseStarzBlock(block, idToKey, sx, dateZone, wantedDates, ar);
                            if (o != null) {
                                String ch = o.optString("channel");
                                List<JSONObject> l = found.get(ch);
                                if (l == null) { l = new ArrayList<>(); found.put(ch, l); }
                                l.add(o);
                            }
                        }
                        if (pos > 0) buf.delete(0, pos);
                    }
                }
            } finally {
                c.disconnect();
            }
        } catch (Throwable ignored) { }

        for (Map.Entry<String, List<JSONObject>> e : found.entrySet()) {
            for (JSONObject o : e.getValue()) {
                try {
                    String date = fmt("yyyy-MM-dd", TimeZone.getDefault()).format(new Date(o.optLong("start")));
                    JSONObject day = days.optJSONObject(date);
                    if (day == null) continue;
                    JSONArray arr = day.optJSONArray("items");
                    if (arr == null) { arr = new JSONArray(); day.put("items", arr); }
                    boolean dup = false;
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject x = arr.optJSONObject(i);
                        if (x == null) continue;
                        if (x.optString("channel").equals(o.optString("channel"))
                                && x.optLong("start") == o.optLong("start")) { dup = true; break; }
                    }
                    if (!dup) arr.put(o);
                } catch (Exception ignored) { }
            }
        }
    }

    private static JSONObject parseStarzBlock(String block, Map<String, String> idToKey,
                                              SimpleDateFormat sx, String zone, Set<String> wantedDates,
                                              boolean ar) {
        try {
            Matcher ms = PROG_START.matcher(block);
            if (!ms.find()) return null;
            String chId = ms.group(5);
            String key = idToKey.get(chId);
            if (key == null) return null;
            Date start = sx.parse(ms.group(1) + " " + ms.group(2));
            Date end = sx.parse(ms.group(3) + " " + ms.group(4));
            if (start == null || end == null) return null;
            Matcher mt = PROG_TITLE.matcher(block);
            if (!mt.find()) return null;
            String title = cleanText(cleanEntities(mt.group(1)));
            if (title.isEmpty()) return null;
            String cat = "";
            Matcher mc = PROG_CAT.matcher(block);
            if (mc.find()) cat = cleanText(cleanEntities(mc.group(1)));
            if (ar) {
                title = EpgAr.translate(title);
                cat = EpgAr.translate(cat);
            }
            JSONObject o = new JSONObject();
            o.put("channel", key);
            o.put("title", title);
            o.put("live", false);
            o.put("category", cat);
            o.put("start", start.getTime());
            o.put("end", end.getTime());
            return o;
        } catch (Exception e) {
            return null;
        }
    }

    private static String cleanEntities(String s) {
        if (s == null) return "";
        return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ");
    }

    static String cleanText(String s) {
        if (s == null) return "";
        String t = TAGS.matcher(s).replaceAll(" ");
        t = t.replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'")
                .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ");
        return SPACES.matcher(t).replaceAll(" ").trim();
    }

    /** 12-hour label (ص/م in Arabic, am/pm in English) in the device timezone for a source epoch millis. */
    static String timeLabel(long epochMs, boolean en) {
        return TimeFmt.hhmm12(epochMs, en);
    }

    /** Weekday + day/month label for a day tab, in the device locale/timezone (bilingual). */
    static String dayTabLabel(String date, boolean en) {
        try {
            Date d = fmt("yyyy-MM-dd", TimeZone.getDefault()).parse(date);
            if (d == null) return date;
            SimpleDateFormat f = new SimpleDateFormat("EEE d MMM", new Locale(en ? "en" : "ar"));
            f.setTimeZone(TimeZone.getDefault());
            return f.format(d);
        } catch (Exception e) {
            return date;
        }
    }
}
