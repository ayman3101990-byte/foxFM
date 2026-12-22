package cc.vulpfm.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * 1.49: «الأحداث المباشرة» (Live events) — the matches and sports events that will be
 * broadcast LIVE for one selected day (today / tomorrow / the following days).
 *
 * Definition (owner, 18 Dec 2026):
 *  - a live event is a match or a sports event that will be broadcast live (true live),
 *    not a repeat, not a studio / pre-match / post-match / magazine programme, and not
 *    an ordinary non-sports programme;
 *  - a repeated match currently on screen is NOT a live event.
 *
 * Sources:
 *  - schedule.json (live-feed.net daily schedule): every listed match is a live broadcast,
 *    with the teams, league and broadcasting channels from live-feed;
 *  - EPG (epg.json / beIN guide): only items flagged live (beIN marks a live broadcast
 *    with live=true; repeats/recorded programmes are live=false), filtered by the rules
 *    above; studio, pre/post-match and multiplex shows are dropped.
 *  - EPG rows that repeat a schedule.json match (same teams, or same league at the same
 *    kick-off time) are dropped so one match is listed once with its full channel list.
 *  - The same EPG event shown on several channels is merged into one row with all channels.
 *
 * Pure logic with no Android framework calls, so it runs in plain JVM unit tests.
 */
final class LiveEvents {

    /** A schedule.json match has no end time; it counts as on air this long after kick-off. */
    static final long SCHEDULE_WINDOW_MS = 120L * 60_000L;
    /** EPG rows starting within this window and sharing the same event key are one event. */
    private static final long GROUP_WINDOW_MS = 30L * 60_000L;
    /** Max kick-off difference when matching an EPG row to a schedule.json match by team. */
    private static final long MATCH_MAX_DIFF_MS = 60L * 60_000L;
    /** Max kick-off difference when matching by league alone (same time slot). */
    private static final long LEAGUE_TIME_DIFF_MS = 20L * 60_000L;

    // Words that mark a repeat / recorded programme (never a live event).
    private static final String[] REPEAT_WORDS = {
            "إعادة", "اعادة", "إعاده", "اعاده", "معاد", "مسجل", "مسجلة", "تسجيل",
            "replay", "repeat", "recorded", "rerun", "re-run"
    };

    // Studio, pre/post-match and magazine programmes around a match — not the event itself.
    private static final String[] SHOW_WORDS = {
            "قبل المباراة", "بعد المباراة", "قبل مباراة", "بعد مباراة",
            "قبل اللقاء", "بعد اللقاء", "قبل المباريات", "بعد المباريات",
            "بين الشوطين", "استوديو", "ستوديو", "تحليل", "مجلة", "برنامج",
            "نشرة", "أخبار", "اخبار", "ملخص", "أهداف", "اهداف", "هايلايت",
            "مباريات متزامنة", "متزامنة",
            "avant match", "apres match", "après match", "pre-match", "post-match",
            "pre match", "post match", "multiplex", "magazine", "studio", "analysis",
            "highlights", "round-up", "roundup", "review", "bulletin", "programme",
            "program", "talk show"
    };

    // Match / sports-event markers (checked on the lower-cased title).
    private static final String[] EVENT_WORDS = {
            "قتال", "نزال", "ملاكمة", "سباق", "جائزة كبرى", "فورمولا", "رالي", "ماراثون",
            "وداع", "نهائي", "نصف نهائي", "ربع نهائي", "قرعة", "ليغا",
            "كأس", "دوري", "بطولة", "كرة القدم على الكراسي", "foot fauteuil",
            "fight", "boxing", "bout", "race", "grand prix", "formula", "motogp",
            "rally", "marathon", "farewell", "final", "semi-final", "quarter-final",
            "draw", "liga", "cup", "league", "championship", "trophy", "tournament"
    };

    private static final String[] NON_SPORT_WORDS = {
            "أفلام", "افلام", "مسلسل", "أخبار", "اخبار", "منوعات", "موسيقى", "أطفال", "وثائقي",
            "movie", "film", "series", "news", "entertainment", "music", "kids", "documentar"
    };

    private LiveEvents() {}

    /** One live event row (a schedule.json match or an EPG live event; channels merged). */
    static final class Event {
        String title = "";        // display title
        String rawTitle = "";     // source title (used for matching / grouping)
        String leagueKey = "";    // GuideKinds league key, may be empty
        String leagueLabel = "";  // display label (league or category)
        String category = "";
        final List<String> channels = new ArrayList<>();
        String homeKey = "";      // schedule.json home team (raw, for matching)
        String awayKey = "";      // schedule.json away team
        long start;
        long end;                 // computed window for schedule rows; real end for EPG rows
        boolean fromSchedule;
        boolean liveNow;
        JSONObject item;          // EPG item (null for schedule rows)
        JSONObject match;         // schedule match (null for EPG rows)
        String groupKey = "";

        String channelLabel() {
            if (channels.isEmpty()) return "";
            String first = channels.get(0);
            if (first == null || first.isEmpty()) return "";
            if (channels.size() == 1) return first;
            return first + " +" + (channels.size() - 1);
        }
    }

    // ---------------------------------------------------------------- classification

    private static boolean containsWord(String text, String[] words) {
        if (text == null) return false;
        String low = text.toLowerCase(Locale.ROOT);
        for (String w : words) {
            if (w != null && !w.isEmpty() && low.contains(w)) return true;
        }
        return false;
    }

    /** True for words that mark a repeat or a recorded programme. */
    static boolean isRepeatTitle(String s) {
        return containsWord(s, REPEAT_WORDS);
    }

    /** True for studio / pre-match / post-match / magazine / news programmes. */
    static boolean isShowTitle(String s) {
        return containsWord(s, SHOW_WORDS);
    }

    /** True when the EPG item is flagged as a live broadcast (true/1/"true"). */
    static boolean isMarkedLive(JSONObject it) {
        if (it == null) return false;
        Object v = it.opt("live");
        if (v instanceof Boolean) return ((Boolean) v).booleanValue();
        if (v instanceof Number) return ((Number) v).intValue() != 0;
        if (v instanceof String) {
            String s = ((String) v).trim().toLowerCase(Locale.ROOT);
            return "1".equals(s) || "true".equals(s) || "yes".equals(s);
        }
        return false;
    }

    /** True when the title names two sides ("A ضد B", "A vs B", "A × B", "A @ B"). */
    static boolean hasMatchSeparator(String title) {
        if (title == null) return false;
        String low = title.toLowerCase(Locale.ROOT).replace('\u00A0', ' ').replaceAll("\\s+", " ");
        low = " " + low.trim() + " ";
        return low.contains(" ضد ") || low.contains(" vs ") || low.contains(" vs. ")
                || low.contains(" v ") || low.contains(" × ") || low.contains(" @ ");
    }

    static boolean isNonSportCategory(String category) {
        return containsWord(category, NON_SPORT_WORDS);
    }

    /** True when the title describes a match or a sports event (not an ordinary show). */
    static boolean isEventTitle(String title, String category) {
        if (title == null) return false;
        if (hasMatchSeparator(title)) return true;
        if (containsWord(title, EVENT_WORDS)) return true;
        return !GuideKinds.leagueKey(title, category).isEmpty();
    }

    /**
     * One EPG item is a live event when: it is marked live (not a repeat), it is not a
     * studio / pre-match / post-match / magazine / news show, and its title is a match
     * or a sports event. Non-sports categories only pass with a clear match title.
     */
    static boolean isLiveEvent(JSONObject it) {
        if (it == null || !isMarkedLive(it)) return false;
        String title = it.optString("title", "").trim();
        if (title.isEmpty()) return false;
        String category = it.optString("category", "").trim();
        long start = it.optLong("start", 0L);
        long end = it.optLong("end", 0L);
        if (start <= 0L || end <= start) return false;
        if (isRepeatTitle(title) || isRepeatTitle(category)) return false;
        if (isShowTitle(title)) return false;
        boolean matchSep = hasMatchSeparator(title);
        if (!matchSep && isNonSportCategory(category)) return false;
        return isEventTitle(title, category);
    }

    // ---------------------------------------------------------------- text normalisation

    /** Lower-cases and folds Arabic letters/diacritics, keeps letters+digits, drops separator words. */
    static String norm(String s) {
        if (s == null) return "";
        String t = s.toLowerCase(Locale.ROOT);
        StringBuilder words = new StringBuilder();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if ((c >= 0x064B && c <= 0x065F) || c == 0x0670 || c == 0x0640) continue;
            switch (c) {
                case 'أ': case 'إ': case 'آ': case 'ٱ': c = 'ا'; break;
                case 'ة': c = 'ه'; break;
                case 'ى': c = 'ي'; break;
                case 'ؤ': c = 'و'; break;
                case 'ئ': c = 'ي'; break;
                case 'ء': continue;
                default: break;
            }
            if (Character.isLetterOrDigit(c)) {
                cur.append(c);
            } else if (cur.length() > 0) {
                appendToken(words, cur.toString());
                cur.setLength(0);
            }
        }
        if (cur.length() > 0) appendToken(words, cur.toString());
        return words.toString();
    }

    private static void appendToken(StringBuilder out, String tok) {
        if ("ضد".equals(tok) || "vs".equals(tok) || "v".equals(tok) || "x".equals(tok)) return;
        out.append(tok);
    }

    /** Event key from an EPG title: the part before " - " (teams), normalised. */
    static String eventKeyOf(String title) {
        String t = title == null ? "" : title.trim();
        int cut = t.indexOf(" - ");
        if (cut > 0) t = t.substring(0, cut);
        return norm(t);
    }

    // ---------------------------------------------------------------- building

    static String localDate(long ms, TimeZone tz) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(tz == null ? TimeZone.getDefault() : tz);
        return f.format(new Date(ms));
    }

    static long parseScheduleStart(JSONObject m) {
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

    /** Maps an EPG guide key (beIN SPORTS 1 …) to the app channel name (Fox FM 1 …). */
    static String appChannelName(String guideKey) {
        if (guideKey == null) return "";
        String k = guideKey.trim();
        if (k.isEmpty()) return "";
        for (String name : Channels.NAMES) {
            String mapped = EpgClient.guideKeyForChannel(name);
            if (mapped != null && mapped.equals(k)) return name;
        }
        return k;
    }

    static Event fromSchedule(JSONObject m, boolean en) {
        Event e = new Event();
        e.fromSchedule = true;
        e.match = m;
        String home = en ? m.optString("homeEn", "") : m.optString("home", "");
        String away = en ? m.optString("awayEn", "") : m.optString("away", "");
        if (home.trim().isEmpty()) home = m.optString("home", "");
        if (away.trim().isEmpty()) away = m.optString("away", "");
        e.title = home.trim() + "  ×  " + away.trim();
        e.rawTitle = m.optString("home", "") + " " + m.optString("away", "");
        e.homeKey = m.optString("home", "");
        e.awayKey = m.optString("away", "");
        String leagueAr = m.optString("league", "");
        String leagueEn = m.optString("leagueEn", "");
        e.category = en ? leagueEn : leagueAr;
        e.leagueKey = GuideKinds.leagueKey(leagueAr + " " + leagueEn, leagueAr + " " + leagueEn);
        e.leagueLabel = e.category.isEmpty() ? leagueAr : e.category;
        JSONArray chs = m.optJSONArray("channels");
        if (chs != null) {
            for (int i = 0; i < chs.length(); i++) {
                JSONObject ch = chs.optJSONObject(i);
                if (ch == null) continue;
                String name = ch.optString("name", "").trim();
                if (!name.isEmpty() && !e.channels.contains(name)) e.channels.add(name);
            }
        }
        e.start = parseScheduleStart(m);
        e.end = 0L;
        e.groupKey = norm(m.optString("home", "")) + "|" + norm(m.optString("away", ""));
        return e;
    }

    static Event fromEpg(JSONObject it, boolean en) {
        Event e = new Event();
        e.fromSchedule = false;
        e.item = it;
        String rawTitle = it.optString("title", "").trim();
        e.rawTitle = rawTitle;
        e.title = EpgClient.displayText(rawTitle, en);
        String rawCategory = it.optString("category", "").trim();
        e.category = EpgClient.displayText(rawCategory, en);
        e.leagueKey = GuideKinds.leagueKey(rawTitle, rawCategory);
        e.leagueLabel = e.leagueKey.isEmpty() ? e.category : GuideKinds.leagueLabel(e.leagueKey, en);
        String channelKey = it.optString("channel", "").trim();
        String channelName = appChannelName(channelKey);
        if (!channelName.isEmpty()) e.channels.add(channelName);
        e.start = it.optLong("start", 0L);
        e.end = it.optLong("end", 0L);
        e.groupKey = eventKeyOf(rawTitle);
        return e;
    }

    /** True when an EPG event already exists in schedule.json for the same day. */
    static boolean matchesSchedule(Event e, List<Event> schedule) {
        if (e == null || schedule == null || schedule.isEmpty()) return false;
        String nt = norm(e.rawTitle);
        for (Event s : schedule) {
            if (s == null) continue;
            long diff = Math.abs(e.start - s.start);
            boolean home = !s.homeKey.isEmpty() && !norm(s.homeKey).isEmpty() && nt.contains(norm(s.homeKey));
            boolean away = !s.awayKey.isEmpty() && !norm(s.awayKey).isEmpty() && nt.contains(norm(s.awayKey));
            if (home && away) return true;
            boolean sameLeague = !s.leagueKey.isEmpty() && s.leagueKey.equals(e.leagueKey);
            if (sameLeague && (home || away) && diff <= MATCH_MAX_DIFF_MS) return true;
            if (sameLeague && diff <= LEAGUE_TIME_DIFF_MS) return true;
        }
        return false;
    }

    /**
     * Live events for one device-local day (yyyy-MM-dd), sorted by start time and with
     * duplicate channels of one event merged. Finished events of today are left out.
     */
    static List<Event> forDay(JSONObject daysMap, JSONArray scheduleMatches, String day,
                              boolean en, long now, TimeZone tz) {
        if (day == null) day = "";
        if (tz == null) tz = TimeZone.getDefault();
        List<Event> schedule = new ArrayList<>();
        if (scheduleMatches != null) {
            for (int i = 0; i < scheduleMatches.length(); i++) {
                JSONObject m = scheduleMatches.optJSONObject(i);
                if (m == null) continue;
                if (!day.equals(m.optString("date", ""))) continue;
                String st = MatchScore.status(m);
                if ("finished".equals(st)) continue; // 1.50: source says finished
                JSONArray chs0 = m.optJSONArray("channels");
                if (chs0 == null || chs0.length() == 0) continue; // 1.5.01: all-league rows without a broadcaster
                Event e = fromSchedule(m, en);
                if (e.start <= 0L) continue;
                long effEnd = e.start + SCHEDULE_WINDOW_MS;
                if ("live".equals(st)) {
                    e.end = Math.max(effEnd, now + 1L);
                    e.liveNow = true;
                } else {
                    if (effEnd <= now && !"live".equals(st)) continue; // already finished
                    e.end = effEnd; // window only; schedule rows show the kick-off time
                    e.liveNow = e.start <= now && now < effEnd;
                }
                schedule.add(e);
            }
        }
        List<Event> epg = new ArrayList<>();
        if (daysMap != null) {
            Set<String> seen = new HashSet<>();
            Iterator<String> keys = daysMap.keys();
            while (keys.hasNext()) {
                Object dayObj = daysMap.opt(keys.next());
                if (!(dayObj instanceof JSONObject)) continue;
                JSONArray items = ((JSONObject) dayObj).optJSONArray("items");
                if (items == null) continue;
                for (int i = 0; i < items.length(); i++) {
                    JSONObject it = items.optJSONObject(i);
                    if (!isLiveEvent(it)) continue;
                    long start = it.optLong("start", 0L);
                    if (!day.equals(localDate(start, tz))) continue;
                    String dedupe = it.optString("channel", "") + "|" + start + "|" + norm(it.optString("title", ""));
                    if (!seen.add(dedupe)) continue;
                    Event e = fromEpg(it, en);
                    if (e.end <= now) continue; // finished
                    e.liveNow = e.start <= now && now < e.end;
                    if (matchesSchedule(e, schedule)) continue;
                    epg.add(e);
                }
            }
        }
        List<Event> all = new ArrayList<>();
        all.addAll(schedule);
        all.addAll(epg);
        Collections.sort(all, new Comparator<Event>() {
            @Override public int compare(Event a, Event b) {
                int c = Long.compare(a.start, b.start);
                if (c != 0) return c;
                return a.title.compareTo(b.title);
            }
        });
        List<Event> merged = new ArrayList<>();
        for (Event e : all) {
            Event target = null;
            if (!e.fromSchedule) {
                for (int i = merged.size() - 1; i >= 0; i--) {
                    Event m = merged.get(i);
                    if (e.start - m.start > GROUP_WINDOW_MS) break;
                    if (m.fromSchedule) continue;
                    if (m.groupKey.equals(e.groupKey)) { target = m; break; }
                }
            }
            if (target == null) {
                merged.add(e);
            } else {
                for (String ch : e.channels) {
                    if (!target.channels.contains(ch)) target.channels.add(ch);
                }
                if (e.end > target.end) target.end = e.end;
                target.liveNow = target.liveNow || e.liveNow;
            }
        }
        return merged;
    }

    /** League filter and «مباشر» (airing now) filter for the live events list. */
    static List<Event> filter(List<Event> events, String leagueKey, boolean liveNowOnly) {
        List<Event> out = new ArrayList<>();
        if (events == null) return out;
        for (Event e : events) {
            if (e == null) continue;
            if (leagueKey != null && !leagueKey.isEmpty() && !leagueKey.equals(e.leagueKey)) continue;
            if (liveNowOnly && !e.liveNow) continue;
            out.add(e);
        }
        return out;
    }
}
