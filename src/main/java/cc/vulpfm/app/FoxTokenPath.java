package cc.vulpfm.app;

import android.os.Build;

import java.io.IOException;
import java.io.Closeable;
import java.io.InputStream;
import java.net.URL;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.util.Arrays;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

/** Token-bearing protected routes for the 33 Fox FM channels. Not a token validation service.
 *  1.5.02: every route (http://vulpfm.cc/&lt;route&gt;?token=...) redirects to
 *  https://rdo.vulpfm.cc/hls/&lt;route&gt;/playlist.m3u8?token=... and its .ts segments live under
 *  /hls/&lt;route&gt;/. Redirects are followed only after strict validation (https, rdo.vulpfm.cc,
 *  the same route and the same token); playlists (application/vnd.apple.mpegurl) and media
 *  segments (video/mp2t) are accepted. */
final class FoxTokenPath {
    private static final String ORIGIN = "https://vulpfm.cc";
    static final String HLS_ORIGIN = "https://rdo.vulpfm.cc";
    static final String HLS_HOST = "rdo.vulpfm.cc";
    private static final String HEX = "0123456789ABCDEF";

    enum State { DENIED, REDIRECT_BLOCKED, UNAVAILABLE, AUDIO_RESPONSE }

    /** Percent-encodes a token into one UTF-8 query value; rejects empty or unsupported input. */
    static String encode(CharSequence token) throws IOException {
        if (token == null || token.length() == 0 || token.length() > 2048)
            throw new IOException("Missing or unsupported token input");
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (Character.isISOControl(c)) throw new IOException("Unsupported token input");
            if (Character.isHighSurrogate(c)) {
                if (++i == token.length() || !Character.isLowSurrogate(token.charAt(i)))
                    throw new IOException("Unsupported token input");
            } else if (Character.isLowSurrogate(c)) throw new IOException("Unsupported token input");
        }
        StringBuilder encoded = new StringBuilder();
        ByteBuffer bytes = StandardCharsets.UTF_8.encode(CharBuffer.wrap(token));
        while (bytes.hasRemaining()) {
            int n = bytes.get() & 255;
            if ((n >= 'a' && n <= 'z') || (n >= 'A' && n <= 'Z') || (n >= '0' && n <= '9')
                    || n == '-' || n == '_' || n == '.' || n == '~') encoded.append((char)n);
            else encoded.append('%').append(HEX.charAt(n >> 4)).append(HEX.charAt(n & 15));
        }
        if (bytes.hasArray()) Arrays.fill(bytes.array(), (byte) 0);
        return encoded.toString();
    }

    /** Never put a prepared URL into an Intent, MediaItem, log, preference or export. */
    static URL prepare(String path, CharSequence token) throws IOException {
        if (!FoxRouteCatalog.isCatalogPath(path)) throw new IOException("Route not allowed");
        return new URL(ORIGIN + path + "?token=" + encode(token));
    }

    /** HTTPS media URL on the HLS origin for a playlist or a .ts segment of a catalog route. */
    static URL hlsUrl(String path, String file, CharSequence token) throws IOException {
        if (!FoxRouteCatalog.isCatalogPath(path)) throw new IOException("Route not allowed");
        if (!isHlsFile(file)) throw new IOException("File not allowed");
        return new URL(HLS_ORIGIN + "/hls/" + route(path) + "/" + file + "?token=" + encode(token));
    }

    private static String route(String path) { return path.substring(1); }

    private static boolean isHlsFile(String file) {
        if (file == null) return false;
        if ("playlist.m3u8".equals(file)) return true;
        return file.matches("[A-Za-z0-9][A-Za-z0-9_.-]*\\.ts") && !file.contains("..");
    }

    /** True for https://rdo.vulpfm.cc/hls/&lt;route&gt;/playlist.m3u8 or segment .ts. */
    static boolean isHlsPath(String path) {
        if (path == null || !path.startsWith("/hls/")) return false;
        String rest = path.substring("/hls/".length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) return false;
        String route = rest.substring(0, slash);
        String file = rest.substring(slash + 1);
        return FoxRouteCatalog.isCatalogPath("/" + route) && isHlsFile(file);
    }

    /** The system TLS trust and hostname verification are never overridden. */
    interface Connector { HttpsURLConnection create(URL request) throws IOException; }

    static final Connector HTTPS = url -> (HttpsURLConnection) url.openConnection(Proxy.NO_PROXY);

    /** Accepts a validated HLS playlist root or media segment. html/json are never playable. */
    static State classify(int code, String contentType, boolean segment) {
        if (code >= 300 && code < 400) return State.REDIRECT_BLOCKED;
        if (code == 401 || code == 403) return State.DENIED;
        if (code != 200) return State.UNAVAILABLE;
        String type = contentType == null ? "" : contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if ("application/vnd.apple.mpegurl".equals(type) || "application/x-mpegurl".equals(type)
                || "audio/mpegurl".equals(type) || "video/mp2t".equals(type))
            return State.AUDIO_RESPONSE;
        if (segment && ("application/octet-stream".equals(type) || "binary/octet-stream".equals(type)))
            return State.AUDIO_RESPONSE;
        return State.UNAVAILABLE;
    }

    /** This exception carries a fixed status only, with no raw exception, headers or URL. */
    static final class Failure extends IOException {
        final State state;
        Failure(State state) { super(state.name()); this.state = state; }
    }

    static final class Stream implements Closeable {
        private final HttpsURLConnection connection;
        private final InputStream body;
        private final long length;
        private Stream(HttpsURLConnection connection, InputStream body, long length) {
            this.connection = connection; this.body = body; this.length = length;
        }
        int read(byte[] buffer, int offset, int length) throws Failure {
            try { return body.read(buffer, offset, length); }
            catch (IOException | RuntimeException ignored) { throw new Failure(State.UNAVAILABLE); }
        }
        long length() { return length; }
        @Override public void close() {
            try { body.close(); } catch (IOException | RuntimeException ignored) { }
            finally { disconnect(connection); }
        }
    }

    static boolean isEncodedToken(String query) {
        if (query == null || !query.startsWith("token=") || query.length() == 6 || query.length() > 18438) return false;
        for (int i = 6; i < query.length(); i++) {
            char c = query.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~') continue;
            if (c != '%' || i + 2 >= query.length() || !isHex(query.charAt(i + 1))
                    || !isHex(query.charAt(i + 2))) return false;
            i += 2;
        }
        return true;
    }

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private static String queryToken(String query) {
        if (!isEncodedToken(query)) return null;
        return query.substring(6);
    }

    private static boolean isInitialUrl(URL url) {
        return url != null && "https".equals(url.getProtocol()) && "vulpfm.cc".equals(url.getHost())
                && url.getPort() == -1 && url.getUserInfo() == null && url.getRef() == null
                && FoxRouteCatalog.isCatalogPath(url.getPath()) && isEncodedToken(url.getQuery());
    }

    private static boolean isHlsUrl(URL url) {
        return url != null && "https".equals(url.getProtocol()) && HLS_HOST.equals(url.getHost())
                && url.getPort() == -1 && url.getUserInfo() == null && url.getRef() == null
                && isHlsPath(url.getPath()) && isEncodedToken(url.getQuery());
    }

    /** Redirects are followed only from the catalog route URL to the matching HLS playlist root,
     *  on the fixed https origin, with the same route and the same encoded token. */
    static URL redirectTarget(URL from, String location) throws Failure {
        if (!isInitialUrl(from) || location == null || location.trim().isEmpty())
            throw new Failure(State.REDIRECT_BLOCKED);
        URL target;
        try { target = new URL(from, location.trim()); }
        catch (IOException | RuntimeException ignored) { throw new Failure(State.REDIRECT_BLOCKED); }
        if (!isHlsUrl(target) || !target.getPath().endsWith("/playlist.m3u8"))
            throw new Failure(State.REDIRECT_BLOCKED);
        String fromRoute = route(from.getPath());
        String expectedPath = "/hls/" + fromRoute + "/playlist.m3u8";
        if (!expectedPath.equals(target.getPath()))
            throw new Failure(State.REDIRECT_BLOCKED);
        String fromToken = queryToken(from.getQuery());
        String toToken = queryToken(target.getQuery());
        if (fromToken == null || toToken == null || !fromToken.equalsIgnoreCase(toToken))
            throw new Failure(State.REDIRECT_BLOCKED);
        return target;
    }

    /** Fail closed, with no arbitrary redirect, retry, public fallback or raw exception diagnostics. */
    static Stream open(URL url, Connector connector) throws Failure {
        HttpsURLConnection connection = null;
        boolean handedOff = false;
        try {
            URL current = url;
            for (int hop = 0; hop < 2; hop++) {
                // Recheck the destination at the transport boundary, including the exact path.
                if (!isInitialUrl(current) && !isHlsUrl(current))
                    throw new Failure(State.UNAVAILABLE);
                connection = connector.create(current);
                if (!current.toExternalForm().equals(connection.getURL().toExternalForm()))
                    throw new Failure(State.UNAVAILABLE);
                connection.setInstanceFollowRedirects(false);
                connection.setUseCaches(false);
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setRequestProperty("Accept",
                        "application/vnd.apple.mpegurl, application/x-mpegURL, video/mp2t");
                connection.setRequestProperty("User-Agent", Urls.PLAYER_UA);
                connection.setRequestProperty("Referer", "https://vulpfm.cc/");
                int code = connection.getResponseCode();
                if (code >= 300 && code < 400) {
                    String location = null;
                    try { location = connection.getHeaderField("Location"); } catch (RuntimeException ignored) { }
                    disconnect(connection);
                    connection = null;
                    URL target = redirectTarget(current, location);
                    current = target;
                    continue;
                }
                boolean segment = current.getPath().endsWith(".ts");
                State state = classify(code, connection.getContentType(), segment);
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
            if (!handedOff && connection != null) disconnect(connection);
        }
    }

    /** 1.5.02: one preflight request with the candidate token for a catalog route.
     *  The token is verified only when the route redirects safely to the HLS playlist
     *  (or returns playable media); the stream is closed at once and no body is kept. */
    static State probe(CharSequence token, int channel, Connector connector) {
        String path = FoxRouteCatalog.path(channel);
        if (path == null) return State.UNAVAILABLE;
        try {
            URL url = prepare(path, token);
            try (Stream ignored = open(url, connector)) {
                return State.AUDIO_RESPONSE;
            }
        } catch (Failure fixed) {
            return fixed.state;
        } catch (IOException | RuntimeException ignored) {
            return State.UNAVAILABLE;
        }
    }

    private static void disconnect(HttpsURLConnection c) {
        try { c.disconnect(); } catch (RuntimeException ignored) { }
    }

    private FoxTokenPath() {}
}
