package cc.vulpfm.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Match schedule + TV channels from live-feed.net (the TV guide page), without any external library.
 *
 * Flow (same as the site itself, no WebView):
 *   1. GET  https://live-feed.net/api/gallery/guide            -> HTML fragment + x-gallery-challenge / x-gallery-revision
 *   2. POST https://live-feed.net/api/key/session              -> body = challenge (text/plain), opens a short session (cookie)
 *   3. POST https://live-feed.net/api/gallery/guide/channels   -> JSON {mode:"details", matches:[scope...], revision} gives
 *                                                                 the real channel names for the masked channel tokens
 *
 * The guide page shows times in Riyadh time (UTC+3, no DST). They are converted here to the device timezone;
 * the original Riyadh time is kept too and shown when it differs from the device time.
 */
final class ScheduleClient {
    static final String GUIDE_API = "https://live-feed.net/api/gallery/guide";
    static final String SESSION_API = "https://live-feed.net/api/key/session";
    static final String CHANNELS_API = "https://live-feed.net/api/gallery/guide/channels";
    static final String SOURCE = "https://live-feed.net/tv-guide";
    /**
     * 1.43: daily match JSON built by the scheduled GitHub Actions workflow (foxFM-updates).
     * The app downloads it from GitHub first and falls back to live-feed directly.
     */
    static final String GITHUB_SCHEDULE_URL =
            "https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/schedule.json";
    /** 1.47: fast CDN copy of the same schedule.json (tried first, in parallel with raw.githubusercontent). */
    static final String CDN_SCHEDULE_URL =
            "https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/schedule.json";
    private static final String GITHUB_SCHEDULE_URL_HTTP =
            "http://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/schedule.json";

    private static final String UA = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
    private static final String SRC_ZONE = "Asia/Riyadh";
    private static final long RETRY_MS = 20_000L;
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;
    private static final int CHANNEL_BATCH = 8;

    private static final ArrayList<Runnable> callbacks = new ArrayList<>();
    private static boolean fetching;
    /** Test hook: Robolectric tests seed a cached schedule and must not hit the network. */
    static boolean testOffline;
    private static long lastAttempt;
    private static String lastAttemptKey = "";

    private ScheduleClient() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("fox_schedule", Context.MODE_PRIVATE);
    }

    private static SimpleDateFormat formatter(String pattern, TimeZone zone) {
        SimpleDateFormat out = new SimpleDateFormat(pattern, Locale.US);
        out.setTimeZone(zone);
        out.setLenient(false);
        return out;
    }

    /** Device-local date for offset days from today (yyyy-MM-dd). */
    static String date(int offset) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.add(java.util.Calendar.DAY_OF_YEAR, offset);
        return formatter("yyyy-MM-dd", TimeZone.getDefault()).format(cal.getTime());
    }

    static final String CACHE_SCHEMA = "v9";

    private static String key() {
        return date(0) + "/" + TimeZone.getDefault().getID() + "/" + CACHE_SCHEMA;
    }

    static boolean isFetching() { return fetching; }

    /** 1.43 stale-while-revalidate: last good schedule stays until a complete new one arrives. */
    static String cached(Context c) {
        return prefs(c).getString("data", null);
    }

    /** 1.50: the schedule is re-checked every 10 min so live/finished scores refresh automatically. */
    private static final long FRESH_MS = 60_000L;

    private static boolean cacheFresh(Context c) {
        if (!key().equals(prefs(c).getString("key", ""))) return false;
        long at = prefs(c).getLong("fetchedMs", 0L);
        return at > 0L && System.currentTimeMillis() - at < FRESH_MS;
    }

    static void refresh(Context context, Runnable done) {
        if (testOffline) return;
        Context app = context.getApplicationContext();
        String key = key();
        if (fetching) {
            if (done != null && !callbacks.contains(done)) callbacks.add(done);
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (cacheFresh(app) || (key.equals(lastAttemptKey) && now - lastAttempt < RETRY_MS)) return;
        startFetch(app, key, done);
    }

    /** 1.47: fetch schedule.json in the background as soon as the app opens (or a tab is shown). */
    static void prefetch(Context context) {
        try { refresh(context.getApplicationContext(), null); } catch (Exception ignored) { }
    }

    /** Pull-to-refresh: ignores the daily cache and the retry window and fetches a fresh schedule now. */
    static void forceRefresh(Context context, Runnable done) {
        if (testOffline) return;
        Context app = context.getApplicationContext();
        String key = key();
        if (fetching) {
            if (done != null && !callbacks.contains(done)) callbacks.add(done);
            return;
        }
        // Keep the previous schedule until the fresh fetch succeeds (stale-while-revalidate).
        lastAttemptKey = "";
        lastAttempt = 0;
        startFetch(app, key, done);
    }


    /** A complete, non-empty schedule JSON only — partial/empty responses never replace the cached table. */
    private static boolean isValidSchedule(String data) {
        if (data == null || data.length() < 50) return false;
        try {
            JSONObject jo = new JSONObject(data);
            JSONArray arr = jo.optJSONArray("matches");
            return arr != null && arr.length() > 0 && data.trim().endsWith("}");
        } catch (Throwable e) {
            return false;
        }
    }

    private static void startFetch(Context app, String key, Runnable done) {
        lastAttemptKey = key;
        lastAttempt = android.os.SystemClock.elapsedRealtime();
        fetching = true;
        if (done != null) callbacks.add(done);
        new Thread(() -> {
            String data = null;
            try { data = load(); } catch (Throwable ignored) { data = null; }
            if (testOffline) data = null;
            if (data != null && isValidSchedule(data)) {
                String old = prefs(app).getString("data", "");
                if (!data.equals(old)) {
                    // 1.5.76: swap cached table in one atomic commit after the new JSON is complete.
                    prefs(app).edit().putString("data", data).putString("key", key)
                            .putLong("fetchedMs", System.currentTimeMillis()).commit();
                } else {
                    prefs(app).edit().putString("key", key)
                            .putLong("fetchedMs", System.currentTimeMillis()).apply();
                }
            }
            new Handler(Looper.getMainLooper()).post(() -> {
                fetching = false;
                ArrayList<Runnable> waiting = new ArrayList<>(callbacks);
                callbacks.clear();
                for (Runnable callback : waiting) {
                    try { callback.run(); } catch (Exception ignored) { }
                }
            });
        }, "fox-schedule").start();
    }

    // ---------------------------------------------------------------- network

    private static final class Resp {
        int code;
        String body = "";
        final Map<String, String> headers = new LinkedHashMap<>();

        String header(String name) {
            String v = headers.get(name.toLowerCase(Locale.US));
            return v == null ? "" : v.trim();
        }
    }

    /** Minimal cookie-aware HttpURLConnection wrapper (the session cookie is only needed during one load). */
    private static final class Http {
        final Map<String, String> cookies = new LinkedHashMap<>();
        final int connectTimeoutMs;
        final int readTimeoutMs;

        Http() { this(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS); }

        Http(int connectTimeoutMs, int readTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
            this.readTimeoutMs = readTimeoutMs;
        }

        Resp request(String urlStr, String method, String body, String contentType) throws Exception {
            HttpURLConnection c = null;
            try {
                URL url = new URL(urlStr);
                c = (HttpURLConnection) url.openConnection();
                c.setInstanceFollowRedirects(true);
                c.setConnectTimeout(connectTimeoutMs);
                c.setReadTimeout(readTimeoutMs);
                c.setRequestMethod(method);
                c.setRequestProperty("User-Agent", UA);
                c.setRequestProperty("Accept-Language", "ar,en;q=0.8");
                c.setRequestProperty("Cache-Control", "no-store");
                c.setRequestProperty("Referer", SOURCE);
                c.setRequestProperty("Origin", "https://live-feed.net");
                if ("GET".equals(method)) {
                    c.setRequestProperty("Accept", "text/html,application/json,*/*");
                } else {
                    c.setRequestProperty("Accept", "*/*");
                }
                if (!cookies.isEmpty()) c.setRequestProperty("Cookie", cookieString());
                if (body != null) {
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", contentType == null ? "text/plain;charset=UTF-8" : contentType);
                    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                    c.setFixedLengthStreamingMode(bytes.length);
                    OutputStream os = c.getOutputStream();
                    os.write(bytes);
                    os.flush();
                    os.close();
                }
                Resp r = new Resp();
                r.code = c.getResponseCode();
                Map<String, List<String>> fields = c.getHeaderFields();
                if (fields != null) {
                    for (Map.Entry<String, List<String>> e : fields.entrySet()) {
                        if (e.getKey() == null) continue;
                        String k = e.getKey().toLowerCase(Locale.US);
                        List<String> vals = e.getValue();
                        if (vals == null) continue;
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < vals.size(); i++) {
                            if (i > 0) sb.append('\n');
                            sb.append(vals.get(i));
                        }
                        r.headers.put(k, sb.toString());
                        if (k.equals("set-cookie")) {
                            for (String v : vals) rememberCookie(v);
                        }
                    }
                }
                InputStream is;
                if (r.code >= 200 && r.code < 400) is = c.getInputStream();
                else is = c.getErrorStream();
                r.body = is == null ? "" : readAll(is);
                return r;
            } finally {
                if (c != null) c.disconnect();
            }
        }

        private void rememberCookie(String setCookie) {
            if (setCookie == null) return;
            int semi = setCookie.indexOf(';');
            String pair = (semi >= 0 ? setCookie.substring(0, semi) : setCookie).trim();
            int eq = pair.indexOf('=');
            if (eq <= 0) return;
            cookies.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
        }

        private String cookieString() {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> e : cookies.entrySet()) {
                if (sb.length() > 0) sb.append("; ");
                sb.append(e.getKey()).append('=').append(e.getValue());
            }
            return sb.toString();
        }
    }

    private static String readAll(InputStream is) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[8192];
        int n;
        while ((n = br.read(buf)) >= 0) sb.append(buf, 0, n);
        br.close();
        return sb.toString();
    }

    // ---------------------------------------------------------------- data holders

    private static final class Channel {
        String token = "";
        String name = "";
        String commentator = "";
        String coverage = "";
        String logo = "";
        String sat = "";
        final List<String> tunings = new ArrayList<>();
        boolean online;
        boolean local;
        boolean limited;
    }

    private static final class ChannelEntry {
        String name = "";
        String icon = "";
    }

    private static final class Match {
        String scope = "";
        String date = "";
        String time = "";
        String nextDay = "0";
        String sport = "";
        String country = "";
        String league = "";
        String leagueAr = "";
        String leagueLogo = "";
        String leagueColorStart = "";
        String leagueColorEnd = "";
        String home = "";
        String homeAr = "";
        String homeLogo = "";
        String away = "";
        String awayAr = "";
        String awayLogo = "";
        String satellites = "";
        List<Channel> channels = new ArrayList<>();
    }

    private static final Pattern ARTICLE = Pattern.compile("<article\\b[^>]*\\bdata-match-card\\b[^>]*>");
    private static final Pattern SPORT = Pattern.compile("data-sport-section=\"([^\"]+)\"");
    private static final Pattern COUNTRY = Pattern.compile("class=\"sch-competition-flag\" title=\"([^\"]+)\"");
    private static final Pattern THEME_START = Pattern.compile("data-theme-header-start=\"([^\"]+)\"");
    private static final Pattern THEME_END = Pattern.compile("data-theme-header-end=\"([^\"]+)\"");
    private static final Pattern TEAM = Pattern.compile("<span class=\"sch-i18n-name\" data-i18n-en=\"([^\"]*)\" data-i18n-ar=\"([^\"]*)\">");
    private static final Pattern TEAM_LOGO = Pattern.compile("<span class=\"sch-compact-team-logo\">\\s*<img[^>]*\\bsrc=\"([^\"]*)\"");
    private static final Pattern SAT_LABEL = Pattern.compile("<span class=\"sch-sat-group-label\"[^>]*>([^<]+)</span>");
    private static final Pattern CH_TOKEN = Pattern.compile("data-chm=\"([^\"]+)\"");
    private static final Pattern CH_NAME = Pattern.compile("<span class=\"sch-chm\"[^>]*>([^<]*)</span>");
    private static final Pattern CH_COMMENT = Pattern.compile("<div class=\"sch-ch-commentator\">([^<]*)</div>");
    private static final Pattern CH_TP = Pattern.compile("<span class=\"sch-ch-tp\">([^<]*)</span>");
    private static final Pattern META_CHALLENGE = Pattern.compile("<meta[^>]*id=\"fk-challenge\"[^>]*content=\"([^\"]+)\"");
    private static final Pattern REVISION_IN_PAGE = Pattern.compile("revision\\s*=\\s*\"([^\"]+)\"");

    // ---------------------------------------------------------------- load

    private static final class RetryLoad extends Exception { RetryLoad() { super("retry"); } }

    private static String load() throws Exception {
        if (testOffline) return null;
        // 1.47: CDN + raw.githubusercontent in parallel (short timeouts), pick the newest valid JSON.
        String remote = loadRemoteSchedule();
        if (remote != null) return remote;
        // 2) direct live-feed fetch stays as fallback.
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return loadOnce();
            } catch (RetryLoad retry) {
                try { Thread.sleep(300); } catch (InterruptedException ignored) { }
            }
        }
        return null;
    }

    /** One schedule.json copy from a URL; null when it is not a valid schedule with matches. */
    private static String fetchScheduleJson(String url) {
        try {
            Resp r = new Http(6000, 9000).request(url, "GET", null, null);
            if (r.code != 200 || r.body == null) return null;
            String body = r.body.trim();
            JSONObject jo = new JSONObject(body);
            JSONArray arr = jo.optJSONArray("matches");
            if (arr == null || arr.length() == 0) return null;
            return body;
        } catch (Exception e) {
            return null;
        }
    }

    /** 1.5.89: raw.githubusercontent first (user IP, no CDN cache); mirrors only as fallback. */
    private static String loadRemoteSchedule() {
        long now = System.currentTimeMillis();
        String bust = "?v=" + now + "&r=" + (int)(Math.random() * 1000000);
        String direct = fetchScheduleJson(GITHUB_SCHEDULE_URL + bust);
        if (direct != null) return direct;
        for (String mirror : new String[]{
                "https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/schedule.json",
                "https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/schedule.json",
                "https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/schedule.json"}) {
            String body = fetchScheduleJson(mirror + bust);
            if (body != null) return body;
        }
        try {
            Resp r = new Http(6000, 9000).request(GITHUB_SCHEDULE_URL_HTTP + bust, "GET", null, null);
            if (r.code == 200 && r.body != null) {
                String body = r.body.trim();
                JSONObject jo = new JSONObject(body);
                JSONArray arr = jo.optJSONArray("matches");
                if (arr != null && arr.length() > 0) return body;
            }
        } catch (Exception ignored) { }
        return null;
    }

    private static String loadOnce() throws Exception {
        Http http = new Http();

        Resp guide = http.request(GUIDE_API, "GET", null, null);
        if (guide.code != 200 || guide.body == null || guide.body.length() < 100) return null;
        String revision = cleanRevision(guide.header("x-gallery-revision"));
        if (revision.isEmpty()) revision = cleanRevision(guide.header("etag"));
        String challenge = guide.header("x-gallery-challenge").trim();

        // The page carries both the challenge meta tag and the revision the script uses; read it
        // when either response header is missing (the API sometimes omits them on a plain 200).
        if (challenge.isEmpty() || revision.isEmpty()) {
            try {
                Resp page = http.request(SOURCE, "GET", null, null);
                String html = page.body == null ? "" : page.body;
                if (challenge.isEmpty()) {
                    Matcher mm = META_CHALLENGE.matcher(html);
                    if (mm.find()) challenge = mm.group(1).trim();
                }
                if (revision.isEmpty()) {
                    Matcher rm = REVISION_IN_PAGE.matcher(html);
                    if (rm.find()) revision = cleanRevision(rm.group(1));
                }
            } catch (Exception ignored) { }
        }

        List<Match> matches = parseFragment(guide.body);
        if (matches.isEmpty()) return null;

        if (!challenge.isEmpty() && !revision.isEmpty()) {
            try {
                Resp sess = http.request(SESSION_API, "POST", challenge, "text/plain;charset=UTF-8");
                if (sess.code < 200 || sess.code >= 300) throw new RetryLoad();
                Map<String, Map<String, ChannelEntry>> names = fetchChannelNames(http, matches, revision, challenge);
                for (Match m : matches) {
                    Map<String, ChannelEntry> map = names.get(m.scope);
                    if (map == null) continue;
                    for (Channel ch : m.channels) {
                        ChannelEntry entry = map.get(ch.token);
                        if (entry == null) continue;
                        if (!entry.name.isEmpty() && hasText(entry.name)) ch.name = entry.name;
                        if (!entry.icon.isEmpty()) ch.logo = resolveAsset(entry.icon);
                    }
                }
            } catch (RetryLoad retry) {
                throw retry;
            } catch (Exception ignored) {
                // keep the schedule even if the channel-name reveal fails
            }
        }

        return toJson(matches);
    }

    private static Map<String, Map<String, ChannelEntry>> fetchChannelNames(Http http, List<Match> matches, String revision, String challenge) throws Exception {
        Map<String, Map<String, ChannelEntry>> out = new LinkedHashMap<>();
        List<String> scopes = new ArrayList<>();
        for (Match m : matches) {
            if (m.scope != null && !m.scope.isEmpty() && !scopes.contains(m.scope)) scopes.add(m.scope);
        }
        // The site itself asks for details one reveal scope at a time (revealDetails); doing the
        // same avoids batch rejections that left every channel masked in 1.32.
        for (String scope : scopes) {
            JSONArray arr = new JSONArray();
            arr.put(scope);
            JSONObject body = new JSONObject();
            body.put("mode", "details");
            body.put("matches", arr);
            body.put("revision", revision);
            String payload = body.toString();

            Resp r = http.request(CHANNELS_API, "POST", payload, "application/json");
            if (r.code == 403) {
                Resp sess = http.request(SESSION_API, "POST", challenge, "text/plain;charset=UTF-8");
                if (sess.code >= 200 && sess.code < 300) r = http.request(CHANNELS_API, "POST", payload, "application/json");
            }
            if (r.code == 409) throw new RetryLoad();
            if (r.code == 429) {
                try { Thread.sleep(900); } catch (InterruptedException ignored) { }
                r = http.request(CHANNELS_API, "POST", payload, "application/json");
            }
            if (r.code == 200 && r.body != null) {
                String raw = r.body.trim();
                if (raw.startsWith("\uFEFF")) raw = raw.substring(1);
                if (raw.startsWith("{")) {
                    JSONObject jo = new JSONObject(raw);
                    Map<String, ChannelEntry> tokens = parseChannelMap(jo, scope);
                    if (!tokens.isEmpty()) out.put(scope, tokens);
                }
            }
            try { Thread.sleep(70); } catch (InterruptedException ignored) { }
        }
        return out;
    }

    /** Reads either {scope:{token:{n,i}}} or a bare {token:{n,i}} map (optionally wrapped in data/result). */
    private static Map<String, ChannelEntry> parseChannelMap(JSONObject root, String scope) {
        Map<String, ChannelEntry> tokens = new LinkedHashMap<>();
        if (root == null) return tokens;
        JSONObject jo = root;
        for (String wrapper : new String[]{"data", "result", "channels"}) {
            JSONObject inner = jo.optJSONObject(wrapper);
            if (inner != null) { jo = inner; break; }
        }
        JSONObject scoped = jo.optJSONObject(scope);
        if (scoped != null && !looksLikeEntry(scoped)) jo = scoped;
        java.util.Iterator<String> tit = jo.keys();
        while (tit.hasNext()) {
            String tok = tit.next();
            JSONObject entry = jo.optJSONObject(tok);
            if (entry == null) continue;
            String name = firstNonEmpty(entry, "n", "name", "channelName", "title");
            String icon = firstNonEmpty(entry, "i", "icon", "logo", "img", "image");
            name = htmlDecode(decodeLink(jsUnescape(name))).trim();
            icon = decodeLink(jsUnescape(icon)).trim();
            if (name.isEmpty() && icon.isEmpty()) continue;
            ChannelEntry ce = new ChannelEntry();
            ce.name = name;
            ce.icon = icon;
            tokens.put(tok, ce);
        }
        return tokens;
    }

    private static boolean looksLikeEntry(JSONObject o) {
        return o != null && (o.has("n") || o.has("i") || o.has("name") || o.has("logo") || o.has("icon"));
    }

    private static String firstNonEmpty(JSONObject o, String... keys) {
        if (o == null) return "";
        for (String k : keys) {
            String v = o.optString(k, "");
            if (v != null && !v.isEmpty() && !"null".equals(v)) return v;
        }
        return "";
    }

    private static boolean hasText(String value) {
        if (value == null) return false;
        for (int i = 0; i < value.length(); i++) if (Character.isLetterOrDigit(value.charAt(i))) return true;
        return false;
    }

    private static String cleanRevision(String value) {
        if (value == null) return "";
        String t = value.trim();
        if (t.startsWith("W/")) t = t.substring(2);
        return t.replace("\"", "").trim();
    }

    /** Repairs escaped slashes (\/ and \u002F) that travel inside JSON/attribute values. */
    static String decodeLink(String value) {
        if (value == null) return "";
        String v = value;
        v = v.replace("\\/", "/");
        v = v.replace("\\u002F", "/").replace("\\u002f", "/");
        v = v.replace("&amp;", "&");
        return v.trim();
    }

    // ---------------------------------------------------------------- parsing

    private static List<Match> parseFragment(String html) {
        List<Match> out = new ArrayList<>();
        List<int[]> bounds = new ArrayList<>();
        List<String> tags = new ArrayList<>();
        Matcher am = ARTICLE.matcher(html);
        while (am.find()) {
            bounds.add(new int[]{am.start(), am.end()});
            tags.add(am.group());
        }
        String sport = "";
        String country = "";
        String themeStart = "";
        String themeEnd = "";
        int cursor = 0;
        for (int i = 0; i < bounds.size(); i++) {
            int start = bounds.get(i)[0];
            int tagEnd = bounds.get(i)[1];
            String between = html.substring(cursor, start);
            Matcher sm = SPORT.matcher(between);
            while (sm.find()) sport = sm.group(1);
            Matcher cm = COUNTRY.matcher(between);
            while (cm.find()) country = htmlDecode(cm.group(1));
            Matcher ts = THEME_START.matcher(between);
            while (ts.find()) themeStart = ts.group(1).trim();
            Matcher te = THEME_END.matcher(between);
            while (te.find()) themeEnd = te.group(1).trim();
            cursor = start;

            String tag = tags.get(i);
            Match m = new Match();
            m.scope = attr(tag, "data-reveal-scope");
            m.date = attr(tag, "data-server-date");
            m.time = TimeFmt.clock24(attr(tag, "data-server-time"));
            m.nextDay = attr(tag, "data-server-next-day");
            m.sport = sport;
            m.country = country;
            m.league = attr(tag, "data-league-title");
            m.leagueAr = attr(tag, "data-league-title-ar");
            m.leagueLogo = resolveAsset(attr(tag, "data-league-icon"));
            m.leagueColorStart = themeStart;
            m.leagueColorEnd = themeEnd;
            m.satellites = attr(tag, "data-sats");

            int close = html.indexOf("</article>", tagEnd);
            if (close < 0) close = (i + 1 < bounds.size()) ? bounds.get(i + 1)[0] : html.length();
            String body = html.substring(tagEnd, close);
            Matcher tm = TEAM.matcher(body);
            int t = 0;
            while (tm.find() && t < 2) {
                String en = htmlDecode(tm.group(1));
                String ar = htmlDecode(tm.group(2));
                if (t == 0) { m.home = en; m.homeAr = ar; }
                else { m.away = en; m.awayAr = ar; }
                t++;
            }
            if (t < 2) continue;

            Matcher lm = TEAM_LOGO.matcher(body);
            int l = 0;
            while (lm.find() && l < 2) {
                String logo = resolveAsset(htmlDecode(lm.group(1)));
                if (l == 0) m.homeLogo = logo;
                else m.awayLogo = logo;
                l++;
            }

            String full = jsUnescape(attr(tag, "data-full-channels"));
            m.channels = parseChannels(full);
            if (m.league.isEmpty()) m.league = m.leagueAr;
            out.add(m);
        }
        return out;
    }

    private static List<Channel> parseChannels(String full) {
        List<Channel> out = new ArrayList<>();
        if (full == null || full.isEmpty()) return out;
        String[] chunks = full.split("<section class=\"sch-sat-block");
        for (int ci = 0; ci < chunks.length; ci++) {
            String block = chunks[ci];
            String sat = "";
            if (ci > 0) {
                Matcher sm = SAT_LABEL.matcher(block);
                if (sm.find()) sat = htmlDecode(sm.group(1)).trim();
            }
            String[] rows = block.split("<div class=\"sch-ch-row\">");
            for (int ri = 1; ri < rows.length; ri++) {
                String row = rows[ri];
                Channel ch = new Channel();
                Matcher tok = CH_TOKEN.matcher(row);
                if (tok.find()) ch.token = tok.group(1);
                Matcher nm = CH_NAME.matcher(row);
                if (nm.find()) ch.name = cleanName(nm.group(1));
                Matcher com = CH_COMMENT.matcher(row);
                if (com.find()) ch.commentator = cleanCommentator(com.group(1));
                ch.local = row.contains("sch-local-badge");
                ch.online = (row.contains("sch-online-badge") || row.contains("sch-channel-link-online")) && !ch.local;
                ch.limited = row.contains("sch-beam-flag");
                ch.sat = sat;
                StringBuilder cov = new StringBuilder();
                Matcher tp = CH_TP.matcher(row);
                while (tp.find()) {
                    String tuning = htmlDecode(tp.group(1)).trim();
                    if (tuning.isEmpty()) continue;
                    ch.tunings.add(tuning);
                    if (cov.length() > 0) cov.append(" | ");
                    if (!sat.isEmpty()) cov.append(sat).append(' ');
                    cov.append(tuning);
                }
                if (cov.length() == 0 && !sat.isEmpty() && !ch.local && !ch.online) cov.append(sat);
                ch.coverage = cov.toString();
                if (!ch.token.isEmpty() || !ch.name.isEmpty() || !ch.commentator.isEmpty() || !ch.coverage.isEmpty()) {
                    out.add(ch);
                }
            }
        }
        return out;
    }

    private static String attr(String tag, String name) {
        String needle = " " + name + "=\"";
        int i = tag.indexOf(needle);
        if (i < 0) {
            needle = name + "=\"";
            i = tag.indexOf(needle);
        }
        if (i < 0) return "";
        int a = i + needle.length();
        int b = tag.indexOf('"', a);
        if (b < 0) return "";
        return htmlDecode(tag.substring(a, b));
    }

    /** Resolves a live-feed.net icon path from the guide JSON to an absolute URL on the same site. */
    static String resolveAsset(String value) {
        if (value == null) return "";
        String v = decodeLink(htmlDecode(value));
        if (v.trim().isEmpty()) return "";
        v = v.trim().replace(" ", "%20");
        if (v.startsWith("//")) v = "https:" + v;
        try {
            URL base = new URL("https://live-feed.net");
            URL url = new URL(base, v);
            String host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.US);
            if (!host.equals("live-feed.net") && !host.equals("www.live-feed.net")) return "";
            String path = url.getPath() == null ? "" : url.getPath();
            if (path.isEmpty() || path.equals("/")) return "";
            // The guide's channel row carries /favicon-32.png as a placeholder, not a real logo.
            if (path.equalsIgnoreCase("/favicon-32.png") || path.equalsIgnoreCase("/favicon.ico")) return "";
            String query = url.getQuery();
            return "https://live-feed.net" + path + (query == null || query.isEmpty() ? "" : "?" + query);
        } catch (Exception e) {
            return "";
        }
    }

    private static String htmlDecode(String s) {
        if (s == null) return "";
        if (s.indexOf('&') < 0) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&') {
                int semi = s.indexOf(';', i);
                if (semi > i && semi - i <= 8) {
                    String ent = s.substring(i + 1, semi);
                    String rep = null;
                    if (ent.equals("quot")) rep = "\"";
                    else if (ent.equals("amp")) rep = "&";
                    else if (ent.equals("lt")) rep = "<";
                    else if (ent.equals("gt")) rep = ">";
                    else if (ent.equals("apos")) rep = "'";
                    else if (ent.equals("nbsp")) rep = " ";
                    else if (ent.startsWith("#x") || ent.startsWith("#X")) {
                        try { rep = new String(Character.toChars(Integer.parseInt(ent.substring(2), 16))); }
                        catch (Exception ignored) { }
                    } else if (ent.startsWith("#")) {
                        try { rep = new String(Character.toChars(Integer.parseInt(ent.substring(1)))); }
                        catch (Exception ignored) { }
                    }
                    if (rep != null) {
                        sb.append(rep);
                        i = semi;
                        continue;
                    }
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /** Decodes the JS-style escaping inside data-full-channels (\" and uXXXX). */
    private static String jsUnescape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                if (n == 'u' && i + 5 < s.length()) {
                    try {
                        sb.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
                        i += 5;
                        continue;
                    } catch (Exception ignored) { }
                }
                if (n == '"') { sb.append('"'); i++; continue; }
                if (n == '\'') { sb.append('\''); i++; continue; }
                if (n == '/') { sb.append('/'); i++; continue; }
                if (n == '\\') { sb.append('\\'); i++; continue; }
                if (n == 'n') { sb.append('\n'); i++; continue; }
                if (n == 'r') { sb.append('\r'); i++; continue; }
                if (n == 't') { sb.append('\t'); i++; continue; }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static String cleanName(String raw) {
        String t = htmlDecode(jsUnescape(raw)).trim();
        for (int i = 0; i < t.length(); i++) {
            if (Character.isLetterOrDigit(t.charAt(i))) return t;
        }
        return "";
    }

    private static String cleanCommentator(String raw) {
        String t = htmlDecode(jsUnescape(raw)).trim();
        int i = 0;
        while (i < t.length() && !Character.isLetterOrDigit(t.charAt(i))) i++;
        return t.substring(i).trim();
    }

    // ---------------------------------------------------------------- output

    private static String toJson(List<Match> matches) throws Exception {
        TimeZone riyadh = TimeZone.getTimeZone(SRC_ZONE);
        SimpleDateFormat sourceFormat = formatter("yyyy-MM-dd HH:mm", riyadh);
        SimpleDateFormat localDate = formatter("yyyy-MM-dd", TimeZone.getDefault());

        Collections.sort(matches, new Comparator<Match>() {
            @Override public int compare(Match a, Match b) {
                int c = a.date.compareTo(b.date);
                if (c != 0) return c;
                return a.time.compareTo(b.time);
            }
        });

        JSONArray arr = new JSONArray();
        for (Match m : matches) {
            String date = m.date, time = TimeFmt.clock24(m.time);
            boolean raw = false;
            String localDay = m.date, localClock = time;
            try {
                Date instant = sourceFormat.parse(m.date + " " + time);
                localDay = localDate.format(instant);
                localClock = TimeFmt.hhmm(instant.getTime());
            } catch (Exception e) {
                raw = true;
            }
            Collections.sort(m.channels, new Comparator<Channel>() {
                @Override public int compare(Channel a, Channel b) {
                    int sa = a.online ? 0 : (a.commentator.isEmpty() ? 2 : 1);
                    int sb = b.online ? 0 : (b.commentator.isEmpty() ? 2 : 1);
                    return sa - sb;
                }
            });

            JSONObject o = new JSONObject();
            o.put("scope", m.scope);
            o.put("date", localDay);
            o.put("time", localClock);
            o.put("riyadhDate", date);
            o.put("riyadhTime", time);
            o.put("timeRaw", raw);
            o.put("sport", m.sport);
            o.put("country", m.country);
            o.put("league", m.leagueAr.isEmpty() ? m.league : m.leagueAr);
            o.put("leagueEn", m.league);
            o.put("leagueLogo", m.leagueLogo);
            o.put("leagueColorStart", m.leagueColorStart);
            o.put("leagueColorEnd", m.leagueColorEnd);
            o.put("home", m.homeAr.isEmpty() ? m.home : m.homeAr);
            o.put("homeEn", m.home);
            o.put("homeLogo", m.homeLogo);
            o.put("away", m.awayAr.isEmpty() ? m.away : m.awayAr);
            o.put("awayEn", m.away);
            o.put("awayLogo", m.awayLogo);
            o.put("satellites", m.satellites);
            JSONArray chs = new JSONArray();
            for (Channel ch : m.channels) {
                JSONObject co = new JSONObject();
                co.put("name", ch.name);
                co.put("commentator", ch.commentator);
                co.put("online", ch.online);
                co.put("local", ch.local);
                co.put("limited", ch.limited);
                co.put("logo", ch.logo);
                co.put("sat", ch.sat);
                JSONArray tps = new JSONArray();
                for (String tuning : ch.tunings) tps.put(tuning);
                co.put("tunings", tps);
                co.put("coverage", ch.coverage);
                chs.put(co);
            }
            o.put("channels", chs);
            arr.put(o);
        }
        JSONObject root = new JSONObject();
        root.put("matches", arr);
        root.put("fetchedZone", TimeZone.getDefault().getID());
        return root.toString();
    }

    // ---------------------------------------------------------------- Arabic labels

    static String sportAr(String sport) {
        if (sport == null) return "";
        switch (sport.trim().toLowerCase(Locale.ROOT)) {
            case "football": return "كرة القدم";
            case "basketball": return "كرة السلة";
            case "tennis": return "التنس";
            case "volleyball": return "الكرة الطائرة";
            case "handball": return "كرة اليد";
            default: return sport;
        }
    }

    static String countryAr(String country) {
        if (country == null) return "";
        switch (country.trim().toLowerCase(Locale.ROOT)) {
            case "spain": return "إسبانيا";
            case "europe": return "أوروبا";
            case "saudi arabia": return "السعودية";
            case "portugal": return "البرتغال";
            case "england": return "إنجلترا";
            case "italy": return "إيطاليا";
            case "germany": return "ألمانيا";
            case "france": return "فرنسا";
            case "netherlands": return "هولندا";
            case "belgium": return "بلجيكا";
            case "turkey": return "تركيا";
            case "scotland": return "إسكتلندا";
            case "egypt": return "مصر";
            case "united arab emirates": return "الإمارات";
            case "qatar": return "قطر";
            case "kuwait": return "الكويت";
            case "morocco": return "المغرب";
            case "algeria": return "الجزائر";
            case "tunisia": return "تونس";
            case "brazil": return "البرازيل";
            case "argentina": return "الأرجنتين";
            case "united states": return "الولايات المتحدة";
            case "world": return "العالم";
            case "international": return "دولي";
            case "africa": return "أفريقيا";
            case "asia": return "آسيا";
            case "south america": return "أمريكا الجنوبية";
            case "north america": return "أمريكا الشمالية";
            case "austria": return "النمسا";
            case "switzerland": return "سويسرا";
            case "greece": return "اليونان";
            case "poland": return "بولندا";
            case "croatia": return "كرواتيا";
            case "serbia": return "صربيا";
            case "romania": return "رومانيا";
            case "russia": return "روسيا";
            case "ukraine": return "أوكرانيا";
            case "japan": return "اليابان";
            case "south korea": return "كوريا الجنوبية";
            case "australia": return "أستراليا";
            case "mexico": return "المكسيك";
            case "colombia": return "كولومبيا";
            case "chile": return "تشيلي";
            case "uruguay": return "أوروغواي";
            case "ecuador": return "الإكوادور";
            case "peru": return "بيرو";
            case "paraguay": return "باراغواي";
            case "venezuela": return "فنزويلا";
            case "bolivia": return "بوليفيا";
            default: return country;
        }
    }
}
