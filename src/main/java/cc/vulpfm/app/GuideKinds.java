package cc.vulpfm.app;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 1.45: EPG classification — channel/content types and leagues, used by the filter
 * chips in the Schedule tab's EPG guide (both Arabic and English labels).
 */
final class GuideKinds {

    static final class Option {
        final String key, ar, en;
        Option(String key, String ar, String en) { this.key = key; this.ar = ar; this.en = en; }
        String label(boolean english) { return english ? en : ar; }
    }

    // Channel and programme content types (the owner asked for sports/news/entertainment/
    // movies/kids/documentaries/religious/music).
    private static final Option[] TYPES = {
            new Option("sports", "رياضية", "Sports"),
            new Option("live", "بث مباشر", "Live"),
            new Option("news", "أخبار", "News"),
            new Option("entertainment", "منوعات", "Entertainment"),
            new Option("movies", "أفلام", "Movies"),
            new Option("kids", "أطفال", "Kids"),
            new Option("documentaries", "وثائقية", "Documentaries"),
            new Option("religious", "دينية", "Religious"),
            new Option("music", "موسيقى", "Music"),
            new Option("other", "أخرى", "Other"),
    };

    // League / competition taxonomy, in the order shown to the listener.
    private static final Option[] LEAGUES = {
            new Option("roshn", "دوري روشن السعودي", "Roshn Saudi League"),
            new Option("acl", "دوري أبطال آسيا", "AFC Champions League"),
            new Option("ucl", "دوري أبطال أوروبا", "UEFA Champions League"),
            new Option("uel", "الدوري الأوروبي", "UEFA Europa League"),
            new Option("uecl", "دوري المؤتمر الأوروبي", "UEFA Conference League"),
            new Option("epl", "الدوري الإنجليزي الممتاز", "English Premier League"),
            new Option("laliga", "الدوري الإسباني", "Spanish LaLiga"),
            new Option("seriea", "الدوري الإيطالي", "Serie A"),
            new Option("bundesliga", "الدوري الألماني", "Bundesliga"),
            new Option("ligue1", "الدوري الفرنسي", "Ligue 1"),
            new Option("caf", "دوري أبطال أفريقيا", "CAF Champions League"),
            new Option("caf_conf", "كأس الكونفدرالية الأفريقية", "CAF Confederations Cup"),
            new Option("gulf", "دوري أبطال الخليج", "Gulf Champions League"),
            new Option("worldcup", "كأس العالم", "World Cup"),
            new Option("intercontinental", "كأس القارات للأندية", "FIFA Intercontinental Cup"),
            new Option("carabao", "كأس الرابطة الإنجليزية", "Carabao Cup"),
            new Option("facup", "كأس الاتحاد الإنجليزي", "FA Cup"),
            new Option("championship", "دوري البطولة الإنجليزية", "English Championship"),
            new Option("francecup", "كأس فرنسا", "French Cup"),
            new Option("turkish", "الدوري التركي", "Turkish Super League"),
            new Option("nba", "دوري كرة السلة الأمريكي", "NBA"),
            new Option("nfl", "دوري كرة القدم الأمريكية", "NFL"),
            new Option("tennis", "تنس", "Tennis"),
            new Option("equestrian", "الفروسية", "Equestrian"),
            new Option("motorsport", "رياضة السيارات", "Motorsport"),
            new Option("boxing", "الملاكمة", "Boxing"),
            new Option("padel", "باديل", "Padel"),
    };

    private GuideKinds() {}

    static Option typeOption(String key) {
        for (Option o : TYPES) if (o.key.equals(key)) return o;
        return null;
    }

    static Option leagueOption(String key) {
        for (Option o : LEAGUES) if (o.key.equals(key)) return o;
        return null;
    }

    static String typeLabel(String key, boolean en) {
        Option o = typeOption(key);
        return o == null ? key : o.label(en);
    }

    static String leagueLabel(String key, boolean en) {
        Option o = leagueOption(key);
        return o == null ? key : o.label(en);
    }

    /** The app's channels: Fox FM Live 1-4 are live streams, the rest are sports channels. */
    static String channelType(String channelName) {
        if (channelName == null) return "other";
        String n = channelName.trim();
        if (n.startsWith("FoX FM Live")) return "live";
        if (n.startsWith("FoX FM ")) return "sports";
        return "other";
    }

    static boolean isChannelType(String key) {
        return "sports".equals(key) || "live".equals(key) || "other".equals(key);
    }

    private static boolean has(String s, String... words) {
        for (String w : words) if (s.contains(w)) return true;
        return false;
    }

    /** Content type of one guide programme, from its category and title. */
    static String contentType(String title, String category) {
        String raw = ((category == null ? "" : category) + " " + (title == null ? "" : title))
                .toLowerCase(Locale.ROOT);
        if (has(raw, "أخبار", "نشرة", "news", "breaking")) return "news";
        if (has(raw, "أطفال", "كرتون", "kids", "cartoon", "children")) return "kids";
        if (has(raw, "أفلام", "فيلم", "سينما", "movies", "movie", "film", "cinema")) return "movies";
        if (has(raw, "وثائق", "وثائقي", "documentar", "history", "nature", "تاريخ", "طبيعة")) return "documentaries";
        if (has(raw, "ديني", "دينية", "قرآن", "islamic", "religious", "quran")) return "religious";
        if (has(raw, "موسيقى", "أغاني", "طرب", "music", "songs", "concert")) return "music";
        if (has(raw, "مسلسلات", "مسلسل", "ترفيه", "منوعات", "series", "entertainment", "interview", "مقابلة"))
            return "entertainment";
        if (has(raw, "رياض", "كرة", "دوري", "بطولة", "football", "sport", "league", "cup", "match",
                "مباراة", "ملخص", "تنس", "فروسية", "سباق", "boxing", "padel", "nba", "nfl", "moto"))
            return "sports";
        return "other";
    }

    static String contentType(JSONObject item) {
        if (item == null) return "other";
        return contentType(item.optString("title", ""), item.optString("category", ""));
    }

    /** League key of a guide programme or match, or "" when it is not a league event. */
    static String leagueKey(String title, String category) {
        String s = ((category == null ? "" : category) + " " + (title == null ? "" : title))
                .toLowerCase(Locale.ROOT);
        if (has(s, "confederations cup", "الكونفدرالية")) return "caf_conf";
        if (has(s, "caf champions", "دوري أبطال أفريقيا", "caf confederation")) return "caf";
        if (has(s, "roshn", "دوري روشن", "الدوري السعودي", "saudi pro league", "saudi league")) return "roshn";
        if (has(s, "afc champions", "دوري أبطال آسيا")) return "acl";
        if (has(s, "دوري أبطال الخليج", "gulf champions", "gcc champions")) return "gulf";
        if (has(s, "دوري أبطال أوروبا", "uefa champions league")) return "ucl";
        if (has(s, "الدوري الأوروبي", "europa league")) return "uel";
        if (has(s, "دوري المؤتمر", "conference league")) return "uecl";
        // motorsport before generic "championship"/"grand prix" checks
        if (has(s, "رياضة السيارات", "فورمولا", "formula 1", "formula one", "motogp", "moto gp", "moto 3",
                "motorsport", "dtm", "porsche cup", "adac", "ferrari challenge", "race 1", "race 2", "main race"))
            return "motorsport";
        if (has(s, "الدوري الإنجليزي الممتاز", "english premier league", "premier league")) return "epl";
        if (has(s, "كأس الرابطة", "carabao")) return "carabao";
        if (has(s, "كأس الاتحاد الإنجليزي", "fa cup")) return "facup";
        if (has(s, "دوري البطولة الإنجليزية", "english league - championship", "skybet", "efl")) return "championship";
        if (has(s, "الدوري الإسباني", "spanish laliga", "spanish league", "laliga", "la liga")) return "laliga";
        if (has(s, "الدوري الإيطالي", "serie a")) return "seriea";
        if (has(s, "الدوري الألماني", "bundesliga")) return "bundesliga";
        if (has(s, "كأس فرنسا", "french cup", "coupe de france")) return "francecup";
        if (has(s, "الدوري الفرنسي", "french league", "ligue 1", "ligue 2")) return "ligue1";
        if (has(s, "الدوري التركي", "turkish super", "super lig")) return "turkish";
        if (has(s, "باديل", "padel", "fip world cup")) return "padel";
        if (has(s, "كأس العالم", "world cup")) return "worldcup";
        if (has(s, "intercontinental", "كأس القارات للأندية")) return "intercontinental";
        if (has(s, "كرة السلة", "basketball", "nba")) return "nba";
        if (has(s, "كرة القدم الأمريكية", "nfl")) return "nfl";
        if (has(s, "تنس", "tennis", "atp", "wta")) return "tennis";
        if (has(s, "فروسية", "equestrian", "jumping", "gcl", "longines")) return "equestrian";
        if (has(s, "الملاكمة", "boxing", "fight night", "friday fights")) return "boxing";
        return "";
    }

    static String leagueKey(JSONObject item) {
        if (item == null) return "";
        return leagueKey(item.optString("title", ""), item.optString("category", ""));
    }

    /** Type options present in the loaded guide (channel types + programme content types). */
    static List<Option> typesPresent(boolean en, List<String> guideChannels,
                                     Map<String, List<JSONObject>> byChannel) {
        LinkedHashMap<String, Option> present = new LinkedHashMap<>();
        for (String ch : guideChannels) {
            String k = channelType(ch);
            Option o = typeOption(k);
            if (o != null) present.put(k, o);
        }
        if (byChannel != null) {
            for (List<JSONObject> items : byChannel.values()) {
                for (JSONObject it : items) {
                    String k = contentType(it);
                    Option o = typeOption(k);
                    if (o != null && !present.containsKey(k)) present.put(k, o);
                }
            }
        }
        List<Option> out = new ArrayList<>();
        for (Option o : TYPES) if (present.containsKey(o.key)) out.add(o);
        return out;
    }

    /** League options present in the loaded guide, in taxonomy order. */
    static List<Option> leaguesPresent(Map<String, List<JSONObject>> byChannel) {
        List<String> keys = new ArrayList<>();
        if (byChannel != null) {
            for (List<JSONObject> items : byChannel.values()) {
                for (JSONObject it : items) {
                    String k = leagueKey(it);
                    if (!k.isEmpty() && !keys.contains(k)) keys.add(k);
                }
            }
        }
        List<Option> out = new ArrayList<>();
        for (Option o : LEAGUES) if (keys.contains(o.key)) out.add(o);
        return out;
    }
}
