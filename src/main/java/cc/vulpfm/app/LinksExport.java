package cc.vulpfm.app;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 1.5.05: the Links tab's downloadable files.
 *  Content: Anis FM audios only (Anis token), Fox FM audios only (Fox token), or both in one
 *  file (Anis first, then Fox — like the owner's sample). Formats: M3U8, M3U, TXT, CFG, XML
 *  and JSON. Anis links always end with "#" and the «معالج ALI» choice writes the numbered
 *  mx/pn/it routes with an A suffix (…/live/mx/1A?token=…#). */
final class LinksExport {
    enum Content { FOX, ANIS, BOTH }
    enum Format {
        M3U8("m3u8", "audio/x-mpegurl"), M3U("m3u", "audio/x-mpegurl"), TXT("txt", "text/plain"),
        CFG("cfg", "text/plain"), XML("xml", "application/xml"), JSON("json", "application/json");
        final String ext, mime;
        Format(String ext, String mime) { this.ext = ext; this.mime = mime; }
    }

    static final int PROC_ALL = 0, PROC_ALI = 1;

    static final class Entry {
        final String name, url;
        Entry(String name, String url) { this.name = name; this.url = url; }
    }

    static String fileName(Content c, Format f) {
        String base = c == Content.FOX ? "FoXFM" : c == Content.ANIS ? "AnisFM" : "FoXFM-AnisFM";
        return base + "." + f.ext;
    }

    static List<Entry> entries(Content content, FoxAccess.Grant fox, AnisAccess.Grant anis, int processor) {
        List<Entry> out = new ArrayList<>();
        // 1.5.06: Fox FM audios come first, Anis FM second, in every combined file.
        if (content == Content.FOX || content == Content.BOTH) {
            if (fox == null) throw new IllegalStateException("Missing FoX token");
            for (int i = 0; i < Channels.NAMES.length; i++) {
                String url = fox.shareable(i);
                if (url == null || url.isEmpty() || url.indexOf('\n') >= 0 || url.indexOf('\r') >= 0)
                    throw new IllegalStateException("Missing FoX URL");
                out.add(new Entry(Channels.NAMES[i], url));
            }
        }
        if (content == Content.ANIS || content == Content.BOTH) {
            if (anis == null) throw new IllegalStateException("Missing Anis token");
            for (int i = 0; i < AnisChannels.count(); i++) {
                String url = anisLink(i, anis, processor);
                if (url == null || url.isEmpty()) throw new IllegalStateException("Missing Anis URL");
                out.add(new Entry(AnisChannels.name(i), url));
            }
        }
        return out;
    }

    /** Anis link with the listener's own token, ending with "#" as the Anis side writes it. */
    static String anisLink(int index, AnisAccess.Grant anis, int processor) {
        String base = AnisChannels.url(index);
        if (base == null || anis == null) return null;
        String share = anis.shareable(index);
        if (share == null || !share.startsWith(base)) return null;
        String query = share.substring(base.length());       // "?token=..."
        if (query.isEmpty()) return null;
        if (processor == PROC_ALI) base = aliRoute(base);
        return base + query + "#";
    }

    /** «معالج ALI» form: …/live/mx/1 -> …/live/mx/1A (also pn and it groups); other Anis
     *  routes and the s2 hosts stay as they are. */
    static String aliRoute(String base) {
        String prefix = "http://radio.anisfm.vip/live/";
        if (base == null || !base.startsWith(prefix)) return base;
        String rest = base.substring(prefix.length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) return base;
        String group = rest.substring(0, slash);
        String num = rest.substring(slash + 1);
        if (!"mx".equals(group) && !"pn".equals(group) && !"it".equals(group)) return base;
        for (int i = 0; i < num.length(); i++)
            if (num.charAt(i) < '0' || num.charAt(i) > '9') return base;
        return base + "A";
    }

    static byte[] build(Content content, Format format, FoxAccess.Grant fox, AnisAccess.Grant anis, int processor) {
        return render(entries(content, fox, anis, processor), format);
    }

    static byte[] render(List<Entry> list, Format format) {
        StringBuilder out = new StringBuilder();
        switch (format) {
            case M3U8:
                out.append("#EXTM3U\n");
                for (Entry e : list)
                    out.append("#EXTINF:-1 tvg-name=\"").append(xmlAttr(e.name)).append("\",").append(e.name)
                            .append('\n').append(e.url).append('\n');
                break;
            case M3U:
                out.append("#EXTM3U\n");
                for (Entry e : list)
                    out.append("#EXTINF:-1,").append(e.name).append('\n').append(e.url).append('\n');
                break;
            case TXT:
                for (Entry e : list) out.append(e.url).append('\n');
                break;
            case CFG:
                out.append("ipaudio: 0|k|\n\n");
                for (Entry e : list)
                    out.append("0|").append(e.name).append('|').append(e.url).append('\n');
                break;
            case XML:
                out.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n<LIST>\n");
                for (Entry e : list)
                    out.append(" <ipaudio name=\"").append(xmlAttr(e.name)).append("\" delay=\"2000\" url=\"")
                            .append(xmlAttr(e.url)).append("\"/>\n");
                out.append("</LIST>\n");
                break;
            case JSON:
                out.append("{\"playlist\":[");
                for (int i = 0; i < list.size(); i++) {
                    Entry e = list.get(i);
                    if (i > 0) out.append(',');
                    out.append("{\"channel\":\"").append(jsonEsc(e.name)).append("\",\"url\":\"")
                            .append(jsonEsc(e.url)).append("\"}");
                }
                out.append("]}");
                break;
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String xmlAttr(String v) {
        if (v == null) return "";
        StringBuilder b = new StringBuilder(v.length() + 8);
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                case '\n': case '\r': break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    private static String jsonEsc(String v) {
        if (v == null) return "";
        StringBuilder b = new StringBuilder(v.length() + 8);
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c == '"' || c == '\\') b.append('\\');
            if (c == '\n' || c == '\r') continue;
            b.append(c);
        }
        return b.toString();
    }

    private LinksExport() {}
}
