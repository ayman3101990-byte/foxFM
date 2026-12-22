package cc.vulpfm.app;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * 1.50: finished/live match status and final score from schedule.json.
 * schedule.json now carries optional additive fields from the results builder:
 *   "status": "finished" | "live" | "scheduled", "homeScore": int, "awayScore": int
 * Older schedules have none of them, so the 1.49 time window stays as the fallback.
 */
final class MatchScore {
    /** A schedule.json match with no explicit end counts as on air this long after kick-off. */
    static final long SCHEDULE_WINDOW_MS = 120L * 60_000L;
    /** A source "live" status older than this is treated as finished even if the script stalled. */
    static final long LIVE_STALE_MS = 150L * 60_000L;

    private MatchScore() {}

    static String status(JSONObject m) {
        return m == null ? "" : m.optString("status", "").trim().toLowerCase(Locale.ROOT);
    }

    static boolean hasScore(JSONObject m) {
        if (m == null) return false;
        if (!m.has("homeScore") || !m.has("awayScore")) return false;
        return !m.isNull("homeScore") && !m.isNull("awayScore");
    }

    /** Score text with the home digit next to the home team (RTL column order: away - home). */
    static String scoreText(JSONObject m, boolean en) {
        if (!hasScore(m)) return "";
        int home = m.optInt("homeScore", 0);
        int away = m.optInt("awayScore", 0);
        return en ? (home + " - " + away) : (away + " - " + home);
    }

    static long startMs(JSONObject m) {
        if (m == null) return 0L;
        String date = m.optString("date", "").trim();
        String time = m.optString("time", "").trim();
        if (date.isEmpty()) return 0L;
        if (time.isEmpty()) time = "00:00";
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            f.setTimeZone(TimeZone.getDefault());
            f.setLenient(false);
            Date d = f.parse(date + " " + time);
            return d == null ? 0L : d.getTime();
        } catch (Exception e) {
            return 0L;
        }
    }

    /** 0 = upcoming, 1 = live now, 2 = finished. Source status wins; else the 2-hour time window. */
    static int state(JSONObject m, long now) {
        if (m == null) return 0;
        String st = status(m);
        long start = startMs(m);
        if ("finished".equals(st)) return 2;
        if ("live".equals(st)) {
            if (start > 0L && now > start + LIVE_STALE_MS) return 2;
            return 1;
        }
        if ("scheduled".equals(st)) return 0; // 1.5.01: source says not started (never guessed finished)
        if ("postponed".equals(st) || "cancelled".equals(st) || "canceled".equals(st)) return 0;
        if (start <= 0L) return 0;
        if (now < start) return 0;
        if (now < start + SCHEDULE_WINDOW_MS) return 1;
        return 2;
    }
}
