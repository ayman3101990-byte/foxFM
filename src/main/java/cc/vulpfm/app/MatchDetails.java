package cc.vulpfm.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * 1.5.01: «تفاصيل المباراة» — the match-information rows of the details dialog.
 *
 * The dialog has two separate sections: «تفاصيل المباراة» (these rows: competition, stage,
 * country, date, kick-off in 12-hour time, status, score, main channel, stadium) and
 * «القنوات الناقلة» (the broadcaster cards with satellite / tuning / commentator, built by
 * the dialog itself). These rows never list the channels, so the two sections differ.
 *
 * Pure logic (no Android framework calls) so it runs in plain JVM unit tests.
 */
final class MatchDetails {

    static final class Row {
        final String label;
        final String value;
        Row(String label, String value) { this.label = label; this.value = value; }
    }

    interface Labels { String t(String key); }

    private MatchDetails() {}

    private static String weekday(int dayOfWeek, boolean en) {
        // Calendar.SUNDAY = 1 ... SATURDAY = 7
        int d = ((dayOfWeek - 1) % 7 + 7) % 7;
        if (en) {
            String[] w = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
            return w[d];
        }
        String[] w = {"الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};
        return w[d];
    }

    /** "2026-12-18" → "الجمعة 18-12-2026" (or "Friday 18-12-2026" in English). */
    static String prettyDate(String iso, boolean en) {
        if (iso == null) return "";
        String s = iso.trim();
        if (s.length() < 10) return s;
        try {
            int y = Integer.parseInt(s.substring(0, 4));
            int mo = Integer.parseInt(s.substring(5, 7));
            int d = Integer.parseInt(s.substring(8, 10));
            Calendar cal = Calendar.getInstance(Locale.US);
            cal.setLenient(false);
            cal.set(y, mo - 1, d, 12, 0, 0);
            cal.set(Calendar.MILLISECOND, 0);
            return weekday(cal.get(Calendar.DAY_OF_WEEK), en) + "  " + d + "-" + mo + "-" + y;
        } catch (Exception e) {
            return s;
        }
    }

    /** First channel name of the match (the main broadcaster), or "" when none is recorded. */
    static String mainChannel(JSONObject m) {
        if (m == null) return "";
        JSONArray chs = m.optJSONArray("channels");
        if (chs == null) return "";
        for (int i = 0; i < chs.length(); i++) {
            JSONObject c = chs.optJSONObject(i);
            if (c == null) continue;
            String n = c.optString("name", "").trim();
            if (!n.isEmpty()) return n;
        }
        return "";
    }

    private static String firstNonEmpty(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return "";
    }

    /**
     * The match facts shown under «تفاصيل المباراة». Empty fields are left out; the main
     * channel shows «غير مدرج» when no broadcaster is recorded. No channel list here.
     */
    static List<Row> rows(JSONObject m, boolean en, Labels labels, long now) {
        List<Row> out = new ArrayList<>();
        if (m == null || labels == null) return out;
        String league = en ? firstNonEmpty(m.optString("leagueEn", ""), m.optString("league", ""))
                : firstNonEmpty(m.optString("league", ""), m.optString("leagueEn", ""));
        if (!league.isEmpty()) out.add(new Row(labels.t("schedCompLabel"), league));
        String stage = en ? firstNonEmpty(m.optString("stageEn", ""), m.optString("stage", ""))
                : firstNonEmpty(m.optString("stage", ""), m.optString("stageEn", ""));
        if (!stage.isEmpty() && !stage.equalsIgnoreCase(league)) out.add(new Row(labels.t("schedStageLabel"), stage));
        String country = en ? m.optString("country", "").trim() : firstNonEmpty(m.optString("countryAr", ""), ScheduleClient.countryAr(m.optString("country", "")));
        if (!country.isEmpty()) out.add(new Row(labels.t("schedCountryLabel"), country));
        String date = prettyDate(m.optString("date", ""), en);
        if (!date.isEmpty()) out.add(new Row(labels.t("schedDateLabel"), date));
        String time = m.optString("time", "").trim();
        if (!time.isEmpty()) {
            String t12 = TimeFmt.clock12(time, en);
            out.add(new Row(labels.t("schedTimeLabel"), t12.isEmpty() ? time : t12));
        }
        int st = MatchScore.state(m, now);
        String status;
        if (st == 1) status = labels.t("schedStatusLive");
        else if (st == 2) status = labels.t("schedStatusEnded");
        else if ("postponed".equals(MatchScore.status(m))) status = labels.t("schedStatusPostponed");
        else status = labels.t("schedStatusUpcoming");
        out.add(new Row(labels.t("schedStatusLabel"), status));
        if (MatchScore.hasScore(m)) out.add(new Row(labels.t("schedScoreLabel"), MatchScore.scoreText(m, en)));
        String main = mainChannel(m);
        out.add(new Row(labels.t("schedMainChannel"), main.isEmpty() ? labels.t("schedNotListed") : main));
        String stadium = firstNonEmpty(m.optString("stadium", ""), m.optString("venue", ""));
        if (!stadium.isEmpty()) out.add(new Row(labels.t("schedStadiumLabel"), stadium));
        return out;
    }
}
