package cc.vulpfm.app;

import java.util.Locale;

/** Link normalization used everywhere a link is uploaded, exported, shown as a link or played:
 *  every http(s) link starts with http rather than https. The MetaMango API base addresses are
 *  deliberately not passed through here, so login and account calls keep working over https. */
final class Urls {
    /** Owner request (18 Dec 2026): the media player's User-Agent is exactly this value. */
    static final String PLAYER_UA = "FoX FM";

    static String http(String url) {
        if (url == null) return "";
        String t = url.trim();
        if (t.length() >= 8 && t.regionMatches(true, 0, "https://", 0, 8)) return "http://" + t.substring(8);
        return t;
    }

    static boolean isHttp(String url) {
        if (url == null) return false;
        String t = url.trim().toLowerCase(Locale.ROOT);
        return t.startsWith("http://") || t.startsWith("https://");
    }

    private Urls() {}
}
