package cc.vulpfm.app;

import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Per-listener token grants and playlist encoding. The app never embeds or generates a
 *  token; the listener pastes their own. 1.5.02: the dialog checks the text format and makes
 *  one preflight request (FoxTokenPath.probe) before saving and starting playback. */
final class FoxAccess {
    /** 1.6.22: strips spaces, newlines, direction marks and any non-token character. */
    static String clean(String input) {
        if (input == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.') sb.append(c);
        }
        return sb.toString();
    }
    enum Result { ACCEPTED, REJECTED }
    enum Format {
        M3U("m3u", "audio/x-mpegurl"), CFG("CFG", "text/plain"), TXT("txt", "text/plain");
        final String extension, mime;
        Format(String extension, String mime) { this.extension = extension; this.mime = mime; }
    }

    interface Grant {
        String playback(int channel);
        String shareable(int channel);
        Integer totalListeners(); // null = unavailable, never an inferred zero
    }

    static final class TokenGrant implements Grant {
        private char[] token;
        TokenGrant(char[] token) { this.token = token; }
        @Override public synchronized String playback(int channel) {
            if (token == null || FoxRouteCatalog.path(channel) == null) return null;
            return ProtectedFoxDataSource.uriFor(channel).toString();
        }
        @Override public synchronized String shareable(int channel) {
            if (token == null || FoxRouteCatalog.path(channel) == null) return null;
            try {
                return "http://vulpfm.cc" + FoxRouteCatalog.path(channel)
                        + "?token=" + FoxTokenPath.encode(CharBuffer.wrap(token));
            } catch (java.io.IOException e) { return null; }
        }
        @Override public Integer totalListeners() { return null; }
        synchronized char[] tokenCopy() { return token == null ? null : token.clone(); }
        synchronized void wipe() {
            if (token != null) Arrays.fill(token, '\0');
            token = null;
        }
    }

    /** Text-only check used before the preflight request: non-blank, bounded and encodable. */
    static boolean wellFormed(String input) {
        String t = clean(input);
        if (t.isEmpty() || t.length() > 2048) return false;
        try { FoxTokenPath.encode(CharBuffer.wrap(t.toCharArray())); return true; }
        catch (java.io.IOException e) { return false; }
    }

    static final class Session {
        private TokenGrant current;
        private int revision;
        Session(String restored) {
            if (restored != null) {
                String t = clean(restored);
                if (!t.isEmpty()) current = new TokenGrant(t.toCharArray());
            }
        }
        TokenGrant grant() { return current; }
        int revision() { return revision; }
        synchronized Result activate(String input) {
            String t = clean(input);
            if (t.isEmpty() || t.length() > 2048) return Result.REJECTED;
            try { FoxTokenPath.encode(CharBuffer.wrap(t.toCharArray())); }
            catch (java.io.IOException e) { return Result.REJECTED; }
            if (current != null) {
                if (t.equals(new String(current.tokenCopy()))) return Result.ACCEPTED;
                current.wipe();
            }
            current = new TokenGrant(t.toCharArray());
            revision++;
            return Result.ACCEPTED;
        }
        synchronized void clear() {
            if (current != null) { current.wipe(); current = null; revision++; }
        }
    }

    static byte[] export(Grant grant, Format format) {
        if (grant == null) throw new IllegalStateException("No token");
        StringBuilder out = new StringBuilder();
        if (format == Format.M3U) out.append("#EXTM3U\n");
        // Same layout as the owner's original FoXFM.CFG (verified against the file, 16 Dec 2026):
        // an "ipaudio: 0|k|" header, one blank line, then "0|<name>|<url>" rows with LF endings.
        if (format == Format.CFG) out.append("ipaudio: 0|k|\n\n");
        for (int i = 0; i < Channels.NAMES.length; i++) {
            String url = grant.shareable(i);
            if (url == null || url.isEmpty() || url.indexOf('\n') >= 0 || url.indexOf('\r') >= 0)
                throw new IllegalStateException("Missing or malformed protected URL");
            if (format == Format.M3U) out.append("#EXTINF:-1,").append(Channels.NAMES[i]).append('\n');
            if (format == Format.CFG) out.append("0|").append(Channels.NAMES[i]).append('|');
            out.append(url).append('\n');
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private FoxAccess() {}
}
