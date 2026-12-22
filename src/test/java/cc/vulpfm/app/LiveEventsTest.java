package cc.vulpfm.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;
import java.util.TimeZone;

import static org.junit.Assert.*;

/** 1.49: live-events logic — true live only, no repeats/ordinary shows, day selection, filters. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class LiveEventsTest {

    private static JSONObject epg(String channel, String title, String category, long start, long end, boolean live) throws Exception {
        return new JSONObject().put("channel", channel).put("title", title).put("category", category)
                .put("start", start).put("end", end).put("live", live);
    }

    private static JSONObject scheduleMatch(String date, String time, String home, String away, String league) throws Exception {
        return new JSONObject().put("date", date).put("time", time).put("home", home).put("away", away)
                .put("homeEn", home).put("awayEn", away).put("league", league).put("leagueEn", league)
                .put("channels", new JSONArray().put(new JSONObject().put("name", "Bein Sport 1")));
    }

    @Test public void repeatAndOrdinaryProgrammesAreNotLiveEvents() throws Exception {
        long t0 = 1_800_000_000_000L;
        // a repeat match currently on screen (live=false) — NOT a live event
        assertFalse(LiveEvents.isLiveEvent(epg("beIN SPORTS 4", "ليون ضد مارسيليا - الدوري الفرنسي - الجولة 14", "الدوري الفرنسي", t0, t0 + 7200000L, false)));
        // a live-marked ordinary programme / studio / pre-match / magazine — NOT a live event
        assertFalse(LiveEvents.isLiveEvent(epg("beIN 1 French", "قبل المباراة نيس ضد تولوز - كأس فرنسا", "الرياضة العامة", t0, t0 + 600000L, true)));
        assertFalse(LiveEvents.isLiveEvent(epg("beIN 1 French", "بعد المباراة نيس ضد تولوز - كأس فرنسا", "الرياضة العامة", t0, t0 + 600000L, true)));
        assertFalse(LiveEvents.isLiveEvent(epg("beIN 1 French", "إكسترا دوري كرة السلة الأمريكي - مجلة 2026 - 2027", "الرياضة العامة", t0, t0 + 1800000L, true)));
        assertFalse(LiveEvents.isLiveEvent(epg("beIN 2 French", "مباريات متزامنة - كأس فرنسا", "الرياضة العامة", t0, t0 + 1800000L, true)));
        assertFalse(LiveEvents.isLiveEvent(epg("Alkass 5", "أخبار", "الرياضة العامة", t0, t0 + 600000L, true)));
        // a live match IS a live event
        assertTrue(LiveEvents.isLiveEvent(epg("beIN SPORTS 1", "بيراميدز ضد الهلال - دوري أبطال أفريقيا الجولة 3", "دوري أبطال أفريقيا", t0, t0 + 7200000L, true)));
        // English guide: live match and live American football "@" match
        assertTrue(LiveEvents.isLiveEvent(epg("beIN 1 English", "Brentford vs Newcastle United - English Premier League - Round 16", "English Premier League", t0, t0 + 7200000L, true)));
        assertTrue(LiveEvents.isLiveEvent(epg("beIN 2 English", "San Francisco 49ers @ Los Angeles Chargers - NFL", "NFL- National Football League", t0, t0 + 7200000L, true)));
        assertFalse(LiveEvents.isLiveEvent(epg("beIN 1 English", "Avant Match Multiplex - Coupe de France Hommes", "Sports General", t0, t0 + 600000L, true)));
    }

    @Test public void daySelectionWorksForTodayTomorrowAndFollowingDays() throws Exception {
        TimeZone tz = TimeZone.getDefault();
        long now = 1_800_000_000_000L;
        long today = now - 60L * 60_000L;              // started an hour ago
        long tomorrow = now + 24L * 60L * 60_000L;
        long dayAfter = now + 48L * 60L * 60_000L;
        String d0 = LiveEvents.localDate(today, tz);
        String d1 = LiveEvents.localDate(tomorrow, tz);
        String d2 = LiveEvents.localDate(dayAfter, tz);

        JSONArray items0 = new JSONArray()
                .put(epg("beIN SPORTS 1", "بيراميدز ضد الهلال - دوري أبطال أفريقيا", "دوري أبطال أفريقيا", today, today + 7200000L, true))
                .put(epg("beIN SPORTS 4", "ليون ضد مارسيليا - الدوري الفرنسي", "الدوري الفرنسي", today - 1200000L, today + 6000000L, false));
        JSONArray items1 = new JSONArray()
                .put(epg("beIN SPORTS 2", "إشبيلية ضد راسينغ سانتاندير - الدوري الإسباني", "الدوري الإسباني", tomorrow, tomorrow + 7200000L, true));
        JSONArray items2 = new JSONArray()
                .put(epg("beIN SPORTS 3", "تشيلسي ضد أستون فيلا - الدوري الإنجليزي الممتاز", "الدوري الإنجليزي الممتاز", dayAfter, dayAfter + 7200000L, true));
        JSONObject days = new JSONObject();
        days.put(d0, new JSONObject().put("date", d0).put("items", items0));
        days.put(d1, new JSONObject().put("date", d1).put("items", items1));
        days.put(d2, new JSONObject().put("date", d2).put("items", items2));

        List<LiveEvents.Event> e0 = LiveEvents.forDay(days, null, d0, false, now, tz);
        assertEquals(1, e0.size());
        assertEquals("بيراميدز ضد الهلال - دوري أبطال أفريقيا", e0.get(0).title);
        assertTrue(e0.get(0).liveNow);
        List<LiveEvents.Event> e1 = LiveEvents.forDay(days, null, d1, false, now, tz);
        assertEquals(1, e1.size());
        assertTrue(e1.get(0).title.contains("إشبيلية"));
        assertFalse(e1.get(0).liveNow);
        List<LiveEvents.Event> e2 = LiveEvents.forDay(days, null, d2, false, now, tz);
        assertEquals(1, e2.size());
        assertTrue(e2.get(0).title.contains("تشيلسي"));
    }

    @Test public void scheduleMatchesAreIncludedDeduplicatedAndFiltered() throws Exception {
        TimeZone tz = TimeZone.getDefault();
        long now = 1_800_000_000_000L;
        long start = now - 30L * 60_000L;
        String day = LiveEvents.localDate(start, tz);
        java.text.SimpleDateFormat hf = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US);
        hf.setTimeZone(tz);
        String hhmm = hf.format(new java.util.Date(start));
        JSONArray sched = new JSONArray().put(scheduleMatch(day, hhmm, "نيس", "تولوز", "كأس فرنسا"));
        JSONArray items = new JSONArray()
                .put(epg("beIN SPORTS 2", "نيس ضد تولوز - كأس فرنسا - 2026", "كأس فرنسا", start, start + 7200000L, true))
                .put(epg("beIN 1 French", "نيس ضد تولوز - كأس فرنسا - كرة القدم 2026 - 2027", "الرياضة العامة", start, start + 7200000L, true))
                .put(epg("beIN XTRA 1", "لانيون ضد لومان - دوري ألمانيا - 2026", "الدوري الألماني", start + 1000000L, start + 8200000L, true))
                .put(epg("beIN 2 French", "لانيون ضد لومان - دوري ألمانيا - 2026", "الدوري الألماني", start + 1000000L, start + 8200000L, true));
        JSONObject days = new JSONObject().put(day, new JSONObject().put("items", items));
        List<LiveEvents.Event> all = LiveEvents.forDay(days, sched, day, false, now, tz);
        assertEquals(2, all.size()); // schedule match (EPG duplicates dropped) + one EPG-only match
        assertTrue(all.get(0).fromSchedule);
        // both channels of the EPG-only match merged into one event
        boolean merged = false;
        for (LiveEvents.Event e : all) {
            if (e.title.contains("لانيون")) {
                merged = e.channels.size() == 2;
            }
        }
        assertTrue("EPG channels of one event should merge", merged);
        // «مباشر» filter: both are airing now
        List<LiveEvents.Event> liveNow = LiveEvents.filter(all, "", true);
        assertEquals(2, liveNow.size());
        assertTrue(liveNow.get(0).fromSchedule);
        // league filter
        assertEquals(1, LiveEvents.filter(all, "francecup", false).size());
        assertTrue(LiveEvents.filter(all, "epl", false).isEmpty());
    }
}
