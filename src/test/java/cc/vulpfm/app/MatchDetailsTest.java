package cc.vulpfm.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

import static org.junit.Assert.*;

/**
 * 1.5.01: the two sections of the match dialog are different.
 * «تفاصيل المباراة» (MatchDetails.rows) = match facts; «القنوات الناقلة» = the channels list.
 * Tested on a match with three broadcasters.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class MatchDetailsTest {

    private static MatchDetails.Labels labels(final boolean en) {
        return new MatchDetails.Labels() {
            @Override public String t(String key) {
                switch (key) {
                    case "schedCompLabel": return en ? "Competition" : "البطولة";
                    case "schedStageLabel": return en ? "Stage" : "الدور";
                    case "schedCountryLabel": return en ? "Country" : "الدولة";
                    case "schedDateLabel": return en ? "Date" : "التاريخ";
                    case "schedTimeLabel": return en ? "Kick-off" : "الوقت";
                    case "schedStatusLabel": return en ? "Status" : "الحالة";
                    case "schedScoreLabel": return en ? "Score" : "النتيجة";
                    case "schedMainChannel": return en ? "Main channel" : "القناة الرئيسية";
                    case "schedStadiumLabel": return en ? "Stadium" : "الملعب";
                    case "schedStatusUpcoming": return en ? "Not started" : "لم تبدأ";
                    case "schedStatusLive": return en ? "Live now" : "مباشر الآن";
                    case "schedStatusEnded": return en ? "Ended" : "انتهت";
                    case "schedStatusPostponed": return en ? "Postponed" : "مؤجلة";
                    case "schedNotListed": return en ? "Not listed" : "غير مدرج";
                    default: return key;
                }
            }
        };
    }

    private static JSONObject multiChannelMatch() throws Exception {
        return new JSONObject()
                .put("date", "2026-12-18").put("time", "19:00")
                .put("leagueKey", "c223")
                .put("league", "دوري أبطال أفريقيا").put("leagueEn", "CAF Champions League")
                .put("stage", "المجموعة د").put("stageEn", "CAF Champions League: Group D")
                .put("country", "Africa").put("countryAr", "إفريقيا")
                .put("sport", "football")
                .put("home", "بيراميدز").put("homeEn", "Pyramids")
                .put("away", "الهلال").put("awayEn", "Al-Hilal")
                .put("status", "finished").put("homeScore", 1).put("awayScore", 1)
                .put("channels", new JSONArray()
                        .put(new JSONObject().put("name", "Bein Sport 1").put("commentator", "جواد بدة"))
                        .put(new JSONObject().put("name", "Time Sport المصرية الارضية").put("commentator", "طارق حسن"))
                        .put(new JSONObject().put("name", "5 Plus [Amos]").put("commentator", "")));
    }

    private static String dump(List<MatchDetails.Row> rows) {
        StringBuilder sb = new StringBuilder();
        for (MatchDetails.Row r : rows) sb.append(r.label).append('=').append(r.value).append('|');
        return sb.toString();
    }

    @Test public void factsAreNotTheChannelList() throws Exception {
        JSONObject m = multiChannelMatch();
        String all = dump(MatchDetails.rows(m, false, labels(false), 1797623000000L));
        assertTrue(all, all.contains("البطولة=دوري أبطال أفريقيا"));
        assertTrue(all, all.contains("الدور=المجموعة د"));
        assertTrue(all, all.contains("الدولة=إفريقيا"));
        assertTrue(all, all.contains("التاريخ=الجمعة  18-12-2026"));
        assertTrue(all, all.contains("الوقت=7:00 م"));
        assertTrue(all, all.contains("الحالة=انتهت"));
        assertTrue(all, all.contains("النتيجة=1 - 1"));
        assertTrue(all, all.contains("القناة الرئيسية=Bein Sport 1"));
        // the other two broadcasters belong to «القنوات الناقلة», never to the facts
        assertFalse(all, all.contains("Time Sport"));
        assertFalse(all, all.contains("5 Plus"));
        assertFalse(all, all.contains("طارق حسن"));
        assertEquals(3, m.getJSONArray("channels").length());
    }

    @Test public void englishLabelsAndTime() throws Exception {
        String all = dump(MatchDetails.rows(multiChannelMatch(), true, labels(true), 1797623000000L));
        assertTrue(all, all.contains("Competition=CAF Champions League"));
        assertTrue(all, all.contains("Stage=CAF Champions League: Group D"));
        assertTrue(all, all.contains("Country=Africa"));
        assertTrue(all, all.contains("Kick-off=7:00 pm"));
        assertTrue(all, all.contains("Status=Ended"));
        assertTrue(all, all.contains("Score=1 - 1"));
    }

    @Test public void liveAndUpcoming() throws Exception {
        JSONObject m = multiChannelMatch().put("status", "live").put("homeScore", 0).put("awayScore", 2);
        String live = dump(MatchDetails.rows(m, false, labels(false), 1797622400000L));
        assertTrue(live, live.contains("الحالة=مباشر الآن"));
        assertTrue(live, live.contains("النتيجة=2 - 0"));
        JSONObject up = new JSONObject().put("date", "2026-12-19").put("time", "21:30")
                .put("league", "الدوري الألماني").put("leagueEn", "Bundesliga")
                .put("country", "Germany").put("countryAr", "ألمانيا")
                .put("home", "بايرن").put("homeEn", "Bayern")
                .put("away", "بريمن").put("awayEn", "Bremen")
                .put("status", "scheduled")
                .put("channels", new JSONArray());
        String rows = dump(MatchDetails.rows(up, false, labels(false), 1797622400000L));
        assertTrue(rows, rows.contains("الحالة=لم تبدأ"));
        assertTrue(rows, rows.contains("الوقت=9:30 م"));
        assertTrue(rows, rows.contains("القناة الرئيسية=غير مدرج"));
        assertFalse(rows, rows.contains("النتيجة")); // no score row before a score exists
    }

    @Test public void postponedStaysUpcoming() throws Exception {
        JSONObject m = new JSONObject().put("date", "2026-12-16").put("time", "18:00")
                .put("status", "postponed").put("league", "دوري").put("leagueEn", "League")
                .put("stage", "المجموعة أ").put("stageEn", "Group A")
                .put("channels", new JSONArray());
        assertEquals(0, MatchScore.state(m, 1797622400000L));
        String rows = dump(MatchDetails.rows(m, false, labels(false), 1797622400000L));
        assertTrue(rows, rows.contains("الحالة=مؤجلة"));
    }
}
