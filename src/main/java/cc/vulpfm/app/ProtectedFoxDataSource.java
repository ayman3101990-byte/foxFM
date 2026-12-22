package cc.vulpfm.app;

import android.annotation.SuppressLint;

import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Network details are deliberately not visible to Media3, its listeners or the media session.
 *  1.5.02: Media3's HLS parser needs a playlist URI whose relative segment links stay on a
 *  protected origin; every request is mapped to the real HLS URL with the token appended at
 *  the transport boundary (playlist first via the catalog route redirect, then .ts segments).
 *  1.5.03: the playlist is fetched here and any absolute/token-bearing segment link is rewritten
 *  to its token-free protected URI before Media3 sees it, so a token URL never reaches Media3. */
@SuppressLint("UnsafeOptInUsageError")
final class ProtectedFoxDataSource extends BaseDataSource {

    /** Opaque Media3-visible URI for a channel's HLS playlist root. */
    static Uri uriFor(int channel) {
        String path = FoxRouteCatalog.path(channel);
        if (path == null) return Uri.parse("foxfm-protected://invalid/playlist.m3u8");
        return Uri.parse("foxfm-protected://rdo.vulpfm.cc/hls/" + path.substring(1) + "/playlist.m3u8");
    }

    static final class Credential {
        private char[] token;
        private final int channel;
        Credential(char[] input, int channel) { token = input; this.channel = channel; }
        synchronized URL urlFor(String file) throws IOException {
            if (token == null) throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
            if (file != null && file.startsWith("/hls/")) {
                if (!FoxTokenPath.isHlsPath(file))
                    throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
                return new URL(FoxTokenPath.HLS_ORIGIN + file + "?token="
                        + FoxTokenPath.encode(CharBuffer.wrap(token)));
            }
            String path = FoxRouteCatalog.path(channel);
            if (path == null) throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
            if ("playlist.m3u8".equals(file)) return FoxTokenPath.prepare(path, CharBuffer.wrap(token));
            return FoxTokenPath.hlsUrl(path, file, CharBuffer.wrap(token));
        }
        synchronized void clear() {
            if (token != null) Arrays.fill(token, '\0');
            token = null;
        }
    }

    private static final int MAX_PLAYLIST_BYTES = 256 * 1024;

    private final Credential credential;
    private final FoxTokenPath.Connector connector;
    private final String route;
    private Uri currentUri;
    private FoxTokenPath.Stream stream;
    private ByteArrayInputStream playlist;

    ProtectedFoxDataSource(Credential credential, FoxTokenPath.Connector connector, int channel) {
        super(true);
        this.credential = credential;
        this.connector = connector;
        String path = FoxRouteCatalog.path(channel);
        this.route = path == null ? "" : path.substring(1);
    }

    /** Extracts the HLS file name from a protected URI of this channel, or null when it is
     *  another origin, another route, empty or trying to escape the HLS directory. */
    private String fileFor(Uri uri) {
        if (uri == null || !"foxfm-protected".equals(uri.getScheme())
                || !"rdo.vulpfm.cc".equals(uri.getHost()) || uri.getPort() != -1
                || uri.getUserInfo() != null || uri.getFragment() != null || uri.getQuery() != null)
            return null;
        String path = uri.getPath();
        if (path == null || !path.startsWith("/hls/") || path.contains("..")) return null;
        if (path.endsWith("/playlist.m3u8")) return path.endsWith("/hls/" + route + "/playlist.m3u8") ? "playlist.m3u8" : null;
        if (FoxTokenPath.isHlsPath(path)) return path;
        return null;
    }

    /** Rewrites every media line of the playlist to the token-free protected URI of this
     *  channel's HLS directory. Relative or absolute links are accepted only when they stay
     *  inside https://rdo.vulpfm.cc/hls/&lt;route&gt;/; anything else fails closed. */
    private byte[] sanitizePlaylist(byte[] raw) throws IOException {
        if (route.isEmpty()) throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
        String[] lines = new String(raw, StandardCharsets.UTF_8).split("\\r?\\n");
        if (lines.length == 0 || !"#EXTM3U".equals(lines[0].trim()))
            throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
        StringBuilder out = new StringBuilder("#EXTM3U\n");
        int media = 0;
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#")) {
                // Keep ordinary playlist tags; refuse anything that carries its own URI (keys, maps).
                if (line.contains("URI=") || line.startsWith("#EXT-X-KEY")
                        || line.startsWith("#EXT-X-SESSION-KEY") || line.startsWith("#EXT-X-MAP"))
                    throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
                out.append(line).append('\n');
                continue;
            }
            String target;
            try {
                URL base = new URL(FoxTokenPath.HLS_ORIGIN + "/hls/" + route + "/playlist.m3u8");
                URL resolved = new URL(base, line);
                if (!"https".equals(resolved.getProtocol()) || !FoxTokenPath.HLS_HOST.equals(resolved.getHost())
                        || resolved.getPort() != -1 || resolved.getUserInfo() != null)
                    throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
                target = resolved.getPath();
            } catch (IOException | RuntimeException bad) {
                if (bad instanceof FoxTokenPath.Failure) throw (FoxTokenPath.Failure) bad;
                throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
            }
            if (!FoxTokenPath.isHlsPath(target))
                throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
            out.append("foxfm-protected://rdo.vulpfm.cc").append(target).append('\n');
            media++;
        }
        if (media == 0) throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Override public long open(DataSpec spec) throws IOException {
        String file = fileFor(spec.uri);
        if (file == null || spec.position != 0 || spec.httpMethod != DataSpec.HTTP_METHOD_GET)
            throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
        transferInitializing(spec);
        URL url = credential.urlFor(file);
        if ("playlist.m3u8".equals(file)) {
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            try (FoxTokenPath.Stream s = FoxTokenPath.open(url, connector)) {
                byte[] chunk = new byte[4096];
                int n;
                while ((n = s.read(chunk, 0, chunk.length)) > 0) {
                    if (raw.size() + n > MAX_PLAYLIST_BYTES)
                        throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
                    raw.write(chunk, 0, n);
                }
            }
            byte[] clean = sanitizePlaylist(raw.toByteArray());
            playlist = new ByteArrayInputStream(clean);
            currentUri = spec.uri;
            transferStarted(spec);
            return clean.length;
        }
        stream = FoxTokenPath.open(url, connector);
        currentUri = spec.uri;
        transferStarted(spec);
        long len = stream.length();
        return len >= 0 ? len : C.LENGTH_UNSET;
    }

    @Override public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) return 0;
        if (stream == null && playlist == null) throw new FoxTokenPath.Failure(FoxTokenPath.State.UNAVAILABLE);
        int read = playlist != null ? playlist.read(buffer, offset, length)
                : stream.read(buffer, offset, length);
        if (read > 0) bytesTransferred(read);
        return read;
    }

    @Override public Uri getUri() { return stream == null && playlist == null ? null : currentUri; }

    @Override public void close() {
        if (stream == null && playlist == null) return;
        try {
            if (stream != null) stream.close();
        } finally {
            stream = null;
            playlist = null;
            transferEnded();
        }
    }
}
