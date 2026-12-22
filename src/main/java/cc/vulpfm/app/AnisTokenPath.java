package cc.vulpfm.app;

import android.os.Build;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.CharBuffer;
import java.util.Locale;

/** Token-bearing routes for the owner's Anis FM list. The catalog itself never contains a
 *  token: the listener's own Anis token is appended at the transport boundary only.
 *  Redirects are followed only inside the Anis stream hosts. */
final class AnisTokenPath {
    private static final String[] HOSTS = {"radio.anisfm.vip", "s2.anisfm.vip", "s2.anisfm.pp.ua"};

    enum State { DENIED, REDIRECT_BLOCKED, UNAVAILABLE, AUDIO_RESPONSE }

    interface Connector { HttpURLConnection create(URL request) throws IOException; }

    static final Connector HTTP = url -> (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);

    static String encode(CharSequence token) throws IOException {
        return FoxTokenPath.encode(token);
    }

    static URL prepare(int index, CharSequence token) throws IOException {
        String base = AnisChannels.url(index);
        if (base == null) throw new IOException("Route not allowed");
        return new URL(base + "?token=" + encode(token));
    }

    private static boolean hostAllowed(String host) {
        if (host == null) return false;
        for (String h : HOSTS) if (h.equals(host)) return true;
        return false;
    }

    private static boolean pathSafe(String path) {
        return path != null && path.startsWith("/") && path.length() > 1 && !path.contains("..")
                && !path.contains("//");
    }

    private static boolean tokenQueryValid(String query) {
        return query != null && query.startsWith("token=") && FoxTokenPath.isEncodedToken(query);
    }

    private static boolean allowed(URL url) {
        return url != null && ("http".equals(url.getProtocol()) || "https".equals(url.getProtocol()))
                && hostAllowed(url.getHost()) && url.getPort() == -1 && url.getUserInfo() == null
                && url.getRef() == null && pathSafe(url.getPath()) && tokenQueryValid(url.getQuery());
    }

    static State classify(int code, String contentType, boolean icy) {
        if (code >= 300 && code < 400) return State.REDIRECT_BLOCKED;
        if (code == 401 || code == 403) return State.DENIED;
        if (code != 200) return State.UNAVAILABLE;
        String type = contentType == null ? "" : contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if (type.isEmpty()) return icy ? State.AUDIO_RESPONSE : State.UNAVAILABLE;
        if (type.startsWith("audio/") || "application/ogg".equals(type) || "application/opus".equals(type)
                || "application/vnd.apple.mpegurl".equals(type) || "application/x-mpegurl".equals(type)
                || "video/mp2t".equals(type) || "application/octet-stream".equals(type)
                || "binary/octet-stream".equals(type))
            return State.AUDIO_RESPONSE;
        return State.UNAVAILABLE;
    }

    static final class Failure extends IOException {
        final State state;
        Failure(State state) { super(state.name()); this.state = state; }
    }

    static final class Stream implements Closeable {
        private final HttpURLConnection connection;
        private final InputStream body;
        private final long length;
        private Stream(HttpURLConnection connection, InputStream body, long length) {
            this.connection = connection; this.body = body; this.length = length;
        }
        int read(byte[] buffer, int offset, int len) throws Failure {
            try { return body.read(buffer, offset, len); }
            catch (IOException | RuntimeException ignored) { throw new Failure(State.UNAVAILABLE); }
        }
        long length() { return length; }
        @Override public void close() {
            try { body.close(); } catch (IOException | RuntimeException ignored) { }
            finally { try { connection.disconnect(); } catch (RuntimeException ignored) { } }
        }
    }

    private static URL redirectTarget(URL from, String location, String encodedToken) throws Failure {
        if (!allowed(from) || location == null || location.trim().isEmpty())
            throw new Failure(State.REDIRECT_BLOCKED);
        URL target;
        try { target = new URL(from, location.trim()); }
        catch (IOException | RuntimeException ignored) { throw new Failure(State.REDIRECT_BLOCKED); }
        if (!("http".equals(target.getProtocol()) || "https".equals(target.getProtocol()))
                || !hostAllowed(target.getHost()) || target.getPort() != -1
                || target.getUserInfo() != null || target.getRef() != null
                || !pathSafe(target.getPath()))
            throw new Failure(State.REDIRECT_BLOCKED);
        try {
            // Keep the token on the redirected request and drop any other query it carried.
            return new URL(target.getProtocol() + "://" + target.getHost() + target.getPath()
                    + "?token=" + encodedToken);
        } catch (IOException e) {
            throw new Failure(State.REDIRECT_BLOCKED);
        }
    }

    static Stream open(URL url, Connector connector) throws Failure {
        HttpURLConnection connection = null;
        boolean handedOff = false;
        try {
            URL current = url;
            for (int hop = 0; hop < 4; hop++) {
                if (!allowed(current)) throw new Failure(State.UNAVAILABLE);
                connection = connector.create(current);
                if (!current.toExternalForm().equals(connection.getURL().toExternalForm()))
                    throw new Failure(State.UNAVAILABLE);
                connection.setInstanceFollowRedirects(false);
                connection.setUseCaches(false);
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setRequestProperty("Accept",
                        "audio/mpeg, audio/aac, audio/aacp, audio/mp4, audio/ogg, "
                                + "application/vnd.apple.mpegurl, video/mp2t, */*");
                connection.setRequestProperty("User-Agent", Urls.PLAYER_UA);
                connection.setRequestProperty("Referer",
                        current.getProtocol() + "://" + current.getHost() + "/");
                int code = connection.getResponseCode();
                if (code >= 300 && code < 400) {
                    String location = null;
                    try { location = connection.getHeaderField("Location"); } catch (RuntimeException ignored) { }
                    String token = current.getQuery().substring(6);
                    try { connection.disconnect(); } catch (RuntimeException ignored) { }
                    connection = null;
                    current = redirectTarget(current, location, token);
                    continue;
                }
                boolean icy = false;
                try { icy = connection.getHeaderField("icy-metaint") != null; } catch (RuntimeException ignored) { }
                State state = classify(code, connection.getContentType(), icy);
                if (state != State.AUDIO_RESPONSE) throw new Failure(state);
                long len = -1L;
                try { len = Build.VERSION.SDK_INT >= 24 ? connection.getContentLengthLong() : connection.getContentLength(); } catch (RuntimeException ignored) { }
                Stream stream = new Stream(connection, connection.getInputStream(), len);
                handedOff = true;
                return stream;
            }
            throw new Failure(State.REDIRECT_BLOCKED);
        } catch (Failure fixed) {
            throw fixed;
        } catch (IOException | RuntimeException ignored) {
            throw new Failure(State.UNAVAILABLE);
        } finally {
            if (!handedOff && connection != null) {
                try { connection.disconnect(); } catch (RuntimeException ignored) { }
            }
        }
    }

    static State probe(CharSequence token, int index, Connector connector) {
        if (AnisChannels.url(index) == null) return State.UNAVAILABLE;
        try {
            URL url = prepare(index, token);
            try (Stream ignored = open(url, connector)) {
                return State.AUDIO_RESPONSE;
            }
        } catch (Failure fixed) {
            return fixed.state;
        } catch (IOException | RuntimeException ignored) {
            return State.UNAVAILABLE;
        }
    }

    private AnisTokenPath() {}
}
