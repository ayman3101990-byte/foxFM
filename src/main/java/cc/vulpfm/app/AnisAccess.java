package cc.vulpfm.app;

import java.nio.CharBuffer;
import java.util.Arrays;

/** Per-listener Anis FM token session. The token is never bundled or generated here. */
final class AnisAccess {
    interface Grant {
        String playback(int channel);
        String shareable(int channel);
    }

    static final class TokenGrant implements Grant {
        private char[] token;
        TokenGrant(char[] token) { this.token = token; }
        @Override public synchronized String playback(int channel) {
            if (token == null || AnisChannels.url(channel) == null) return null;
            return ProtectedAnisDataSource.uriFor(channel).toString();
        }
        @Override public synchronized String shareable(int channel) {
            if (token == null || AnisChannels.url(channel) == null) return null;
            try {
                return AnisChannels.url(channel) + "?token=" + AnisTokenPath.encode(CharBuffer.wrap(token));
            } catch (java.io.IOException e) { return null; }
        }
        synchronized char[] tokenCopy() { return token == null ? null : token.clone(); }
        synchronized void wipe() {
            if (token != null) Arrays.fill(token, '\0');
            token = null;
        }
    }

    static final class Session {
        private TokenGrant current;
        private int revision;
        Session(String restored) {
            if (restored != null) {
                String t = restored.trim();
                if (!t.isEmpty()) current = new TokenGrant(t.toCharArray());
            }
        }
        TokenGrant grant() { return current; }
        int revision() { return revision; }
        synchronized FoxAccess.Result activate(String input) {
            String t = input == null ? "" : input.trim();
            if (!FoxAccess.wellFormed(t)) return FoxAccess.Result.REJECTED;
            if (current != null) {
                if (t.equals(new String(current.tokenCopy()))) return FoxAccess.Result.ACCEPTED;
                current.wipe();
            }
            current = new TokenGrant(t.toCharArray());
            revision++;
            return FoxAccess.Result.ACCEPTED;
        }
        synchronized void clear() {
            if (current != null) { current.wipe(); current = null; revision++; }
        }
    }

    private AnisAccess() {}
}
