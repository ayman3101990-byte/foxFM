package cc.vulpfm.app;

import android.annotation.SuppressLint;

import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSpec;
import java.io.IOException;
import java.net.URL;
import java.nio.CharBuffer;
import java.util.Arrays;

/** Opaque Media3 source for Anis FM audio: token URLs stay at the transport boundary. */
@SuppressLint("UnsafeOptInUsageError")
final class ProtectedAnisDataSource extends BaseDataSource {
    static Uri uriFor(int channel) {
        return Uri.parse("anisfm-protected://stream/" + channel);
    }

    static final class Credential {
        private char[] token;
        private final int channel;
        Credential(char[] input, int channel) { token = input; this.channel = channel; }
        synchronized URL url() throws IOException {
            if (token == null) throw new AnisTokenPath.Failure(AnisTokenPath.State.UNAVAILABLE);
            return AnisTokenPath.prepare(channel, CharBuffer.wrap(token));
        }
        synchronized void clear() {
            if (token != null) Arrays.fill(token, '\0');
            token = null;
        }
    }

    private final Credential credential;
    private final AnisTokenPath.Connector connector;
    private final int channel;
    private Uri currentUri;
    private AnisTokenPath.Stream stream;

    ProtectedAnisDataSource(Credential credential, AnisTokenPath.Connector connector, int channel) {
        super(true);
        this.credential = credential;
        this.connector = connector;
        this.channel = channel;
    }

    private boolean matches(Uri uri) {
        return uri != null && "anisfm-protected".equals(uri.getScheme())
                && "stream".equals(uri.getHost()) && uri.getPort() == -1
                && uri.getUserInfo() == null && uri.getFragment() == null && uri.getQuery() == null
                && ("/" + channel).equals(uri.getPath());
    }

    @Override public long open(DataSpec spec) throws IOException {
        if (!matches(spec.uri) || spec.position != 0 || spec.httpMethod != DataSpec.HTTP_METHOD_GET)
            throw new AnisTokenPath.Failure(AnisTokenPath.State.UNAVAILABLE);
        transferInitializing(spec);
        stream = AnisTokenPath.open(credential.url(), connector);
        currentUri = spec.uri;
        transferStarted(spec);
        long len = stream.length();
        return len >= 0 ? len : C.LENGTH_UNSET;
    }

    @Override public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) return 0;
        if (stream == null) throw new AnisTokenPath.Failure(AnisTokenPath.State.UNAVAILABLE);
        int read = stream.read(buffer, offset, length);
        if (read > 0) bytesTransferred(read);
        return read;
    }

    @Override public Uri getUri() { return stream == null ? null : currentUri; }

    @Override public void close() {
        if (stream == null) return;
        try { stream.close(); }
        finally { stream = null; transferEnded(); }
    }
}
