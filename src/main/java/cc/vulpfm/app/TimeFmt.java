package cc.vulpfm.app;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 1.48: one place for every clock shown in the app — 12-hour with «ص»/«م» in Arabic and
 * am/pm in English. The device locale's 12/24-hour setting is ignored on purpose.
 * Internally (cache, sorting) times stay 24-hour "HH:mm".
 */
final class TimeFmt {

    private static final Pattern H24 = Pattern.compile("^\\s*(\\d{1,2})\\s*[:.]\\s*(\\d{2})(?:\\s*[:.]\\s*\\d{2})?\\s*$");
    private static final Pattern H12 = Pattern.compile(
            "^\\s*(\\d{1,2})\\s*[:.]\\s*(\\d{2})(?:\\s*[:.]\\s*\\d{2})?\\s*([AaPp]\\.?\\s*[Mm]?\\.?|ص|م)\\s*$");

    private TimeFmt() {}

    /** Epoch millis → "HH:mm" (24-hour) in the device timezone — internal use only. */
    static String hhmm(long epochMs) {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.US);
        f.setTimeZone(TimeZone.getDefault());
        f.setLenient(true);
        return f.format(new Date(epochMs));
    }

    /** Epoch millis → 12-hour label in the device timezone, e.g. "7:30 pm" or "7:30 م". */
    static String hhmm12(long epochMs, boolean en) {
        Calendar cal = Calendar.getInstance(TimeZone.getDefault(), Locale.US);
        cal.setTimeInMillis(epochMs);
        return fmt12(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), en);
    }

    /** 24-hour h/min → 12-hour label with the language's suffix. */
    static String fmt12(int h24, int min, boolean en) {
        boolean pm = h24 >= 12;
        int h = h24 % 12;
        if (h == 0) h = 12;
        String suffix = en ? (pm ? "pm" : "am") : (pm ? "م" : "ص");
        return String.format(Locale.US, "%d:%02d %s", h, min, suffix);
    }

    /** Any clock string (24h, "7:30 PM", "7:30 م") → 12-hour label; unparseable text is returned trimmed. */
    static String clock12(String raw, boolean en) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        Matcher m24 = H24.matcher(s);
        if (m24.matches()) {
            int h = Integer.parseInt(m24.group(1));
            int min = Integer.parseInt(m24.group(2));
            if (h >= 0 && h < 24 && min >= 0 && min < 60) return fmt12(h, min, en);
        }
        Matcher m12 = H12.matcher(s);
        if (m12.matches()) {
            int h = Integer.parseInt(m12.group(1));
            int min = Integer.parseInt(m12.group(2));
            if (h >= 1 && h <= 12 && min >= 0 && min < 60) {
                String mark = m12.group(3).replace(".", "").replace(" ", "").toLowerCase(Locale.ROOT);
                boolean pm = mark.startsWith("p") || mark.equals("م");
                if (h == 12) h = 0;
                if (pm) h += 12;
                return fmt12(h, min, en);
            }
        }
        return s;
    }

    /** Any clock string → "HH:mm" 24-hour; unparseable text is returned trimmed. */
    static String clock24(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        Matcher m24 = H24.matcher(s);
        if (m24.matches()) {
            int h = Integer.parseInt(m24.group(1));
            int min = Integer.parseInt(m24.group(2));
            if (h >= 0 && h < 24 && min >= 0 && min < 60) return pad(h, min);
        }
        Matcher m12 = H12.matcher(s);
        if (m12.matches()) {
            int h = Integer.parseInt(m12.group(1));
            int min = Integer.parseInt(m12.group(2));
            if (h >= 1 && h <= 12 && min >= 0 && min < 60) {
                String mark = m12.group(3).replace(".", "").replace(" ", "").toLowerCase(Locale.ROOT);
                boolean pm = mark.startsWith("p") || mark.equals("م");
                if (h == 12) h = 0;
                if (pm) h += 12;
                return pad(h, min);
            }
        }
        return s;
    }

    private static String pad(int h, int min) {
        return String.format(Locale.US, "%02d:%02d", h, min);
    }
}
