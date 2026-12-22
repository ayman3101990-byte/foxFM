package cc.vulpfm.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;
import java.util.Locale;

/**
 * 1.44: current Fox FM listener count for the Home capsule.
 * Asks https://vulpfm.cc/api/stats first and falls back to the AzuraCast style
 * https://vulpfm.cc/api/nowplaying (sum of listeners.total). The answer shape of
 * /api/stats can differ, so the parser accepts the usual keys
 * (listeners, total_listeners, current_listeners, count, online, ...) at top level
 * or inside data/stats/station objects, a bare number, or a plain JSON array.
 */
final class StatsClient {
    static final String STATS_URL = "https://vulpfm.cc/api/stats";
    static final String FALLBACK_URL = "https://vulpfm.cc/api/nowplaying";
    private static final String UA = "FoX FM";
    private static final int MAX_BYTES = 131072;

    private StatsClient() {}

    /** Returns the listener count, or -1 when no source answered with a number. */
    static int fetchListeners() {
        int n = fetchFrom(STATS_URL, false);
        if (n < 0) n = fetchFrom(FALLBACK_URL, true);
        return n;
    }

    private static int fetchFrom(String urlStr, boolean nowPlaying) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(urlStr).openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("Accept", "application/json, text/plain, */*");
            c.setRequestProperty("Cache-Control", "no-cache");
            c.setRequestProperty("User-Agent", UA);
            if (c.getResponseCode() != 200) return -1;
            String body;
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_BYTES) break;
                    out.write(buf, 0, n);
                }
                body = out.toString("UTF-8");
            }
            return parse(body, nowPlaying);
        } catch (Throwable ignored) {
            return -1;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static int parse(String text, boolean nowPlaying) {
        if (text == null) return -1;
        String t = text.trim();
        if (t.isEmpty()) return -1;
        try {
            if (t.startsWith("[")) {
                JSONArray arr = new JSONArray(t);
                if (arr.length() == 0) return nowPlaying ? 0 : -1;
                int sum = 0;
                boolean any = false;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    int v = fromObject(o, 0, nowPlaying);
                    if (v >= 0) { sum += v; any = true; }
                }
                return any ? sum : -1;
            }
            if (t.startsWith("{")) {
                JSONObject o = new JSONObject(t);
                return fromObject(o, 0, nowPlaying);
            }
        } catch (Throwable ignored) { }
        // Bare number, e.g. "1234"
        try { return Integer.parseInt(t.replace("\"", "")); } catch (Throwable ignored) { }
        return -1;
    }

    private static final String[] KEYS = {
            "listeners", "total_listeners", "current_listeners", "listeners_count",
            "listenersCount", "currentListeners", "totalListeners", "listenerCount",
            "online", "active", "current", "count", "total", "unique"
    };
    private static final String[] NEST_KEYS = {
            "data", "stats", "summary", "station", "result", "payload", "nowplaying", "live"
    };

    private static int fromObject(JSONObject o, int depth, boolean nowPlaying) {
        if (o == null || depth > 3) return -1;
        for (String k : KEYS) {
            if (!o.has(k) || o.isNull(k)) continue;
            int v = asNumber(o.opt(k));
            if (v >= 0) return v;
            Object raw = o.opt(k);
            if (raw instanceof JSONObject) {
                JSONObject sub = (JSONObject) raw;
                for (String sk : new String[]{"total", "current", "unique", "count", "listeners", "online"}) {
                    if (sub.has(sk)) {
                        int sv = asNumber(sub.opt(sk));
                        if (sv >= 0) return sv;
                    }
                }
            }
        }
        if (nowPlaying && o.has("listeners")) {
            int v = asNumber(o.opt("listeners"));
            if (v >= 0) return v;
        }
        for (String k : NEST_KEYS) {
            Object raw = o.opt(k);
            if (raw instanceof JSONObject) {
                int v = fromObject((JSONObject) raw, depth + 1, nowPlaying);
                if (v >= 0) return v;
            } else if (raw instanceof JSONArray) {
                JSONArray arr = (JSONArray) raw;
                int sum = 0;
                boolean any = false;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject sub = arr.optJSONObject(i);
                    if (sub == null) continue;
                    int v = fromObject(sub, depth + 1, nowPlaying);
                    if (v >= 0) { sum += v; any = true; }
                }
                if (any) return sum;
            }
        }
        // Last resort: first numeric-looking value in the object (skip booleans/ids/strings).
        if (depth == 0) {
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String key = it.next();
                String k = key.toLowerCase(Locale.US);
                if (k.equals("id") || k.equals("status") || k.equals("code") || k.endsWith("_id")) continue;
                int v = asNumber(o.opt(key));
                if (v >= 0) return v;
            }
        }
        return -1;
    }

    private static int asNumber(Object raw) {
        if (raw == null) return -1;
        if (raw instanceof Boolean) return -1;
        if (raw instanceof Number) {
            double d = ((Number) raw).doubleValue();
            if (d < 0 || d > 100000000d) return -1;
            return (int) Math.round(d);
        }
        if (raw instanceof String) {
            String s = ((String) raw).trim();
            if (s.matches("\\d{1,9}")) {
                try { return Integer.parseInt(s); } catch (Exception ignored) { }
            }
        }
        return -1;
    }
}
