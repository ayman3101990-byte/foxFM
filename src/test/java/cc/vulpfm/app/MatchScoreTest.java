package cc.vulpfm.app;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/** 1.50: finished/live status and score from schedule.json result fields. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class MatchScoreTest {

    private static JSONObject m(String date, String time, String status, Integer home, Integer away) throws Exception {
        JSONObject o = new JSONObject().put("date", date).put("time", time);
        if (status != null) o.put("status", status);
        if (home != null && away != null) o.put("homeScore", home).put("awayScore", away);
        return o;
    }

    private static long at(String date, String time) throws Exception {
        return MatchScore.startMs(new JSONObject().put("date", date).put("time", time));
    }

    @Test public void finishedWithScore() throws Exception {
        JSONObject o = m("2026-12-18", "20:00", "finished", 3, 1);
        assertTrue(MatchScore.hasScore(o));
        assertEquals("3 - 1", MatchScore.scoreText(o, true));
        // Arabic RTL row: away on the left, home on the right -> away digit first
        assertEquals("1 - 3", MatchScore.scoreText(o, false));
        assertEquals(2, MatchScore.state(o, at("2026-12-18", "21:00")));
        // explicit finished wins even before the 2-hour window ends
        assertEquals(2, MatchScore.state(o, at("2026-12-18", "20:30")));
    }

    @Test public void liveWithScore() throws Exception {
        JSONObject o = m("2026-12-18", "20:30", "live", 0, 6);
        assertEquals("6 - 0", MatchScore.scoreText(o, false));
        assertEquals(1, MatchScore.state(o, at("2026-12-18", "21:30")));
    }

    @Test public void fallbackToTimeWindowWhenNoStatus() throws Exception {
        JSONObject o = m("2026-12-18", "20:00", null, null, null);
        assertFalse(MatchScore.hasScore(o));
        assertEquals(0, MatchScore.state(o, at("2026-12-18", "19:00")));
        assertEquals(1, MatchScore.state(o, at("2026-12-18", "21:00")));
        assertEquals(2, MatchScore.state(o, at("2026-12-18", "22:30")));
        assertEquals("", MatchScore.scoreText(o, false));
    }

    @Test public void nullScoresAreNotShown() throws Exception {
        JSONObject o = new JSONObject().put("date", "2026-12-18").put("time", "20:00")
                .put("status", "finished").put("homeScore", JSONObject.NULL).put("awayScore", JSONObject.NULL);
        assertFalse(MatchScore.hasScore(o));
        assertEquals(2, MatchScore.state(o, 0L));
    }

    @Test public void scheduledWithoutScores() throws Exception {
        JSONObject o = m("2026-12-18", "23:00", "scheduled", null, null);
        assertFalse(MatchScore.hasScore(o));
        assertEquals(0, MatchScore.state(o, at("2026-12-18", "20:00")));
    }
}
