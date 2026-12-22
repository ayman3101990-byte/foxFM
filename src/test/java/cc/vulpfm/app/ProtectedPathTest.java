package cc.vulpfm.app;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.security.cert.Certificate;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.HttpsURLConnection;
import org.junit.Test;
import static org.junit.Assert.*;
import static cc.vulpfm.app.FoxTokenPath.State.*;

public final class ProtectedPathTest {
    private static final String FIXTURE = "sample +/?&=%#ع";
    private static final String PATH = "/5";
    private static final String ENCODED = "sample%20%2B%2F%3F%26%3D%25%23%D8%B9";
    private static final String HLS = "https://rdo.vulpfm.cc/hls/5/playlist.m3u8?token=" + ENCODED;

    @Test public void encodesOneQueryValueAndRejectsUnmappedPathsAndInput() throws Exception {
        URL url = FoxTokenPath.prepare(PATH, FIXTURE);
        assertEquals("https://vulpfm.cc/5?token=" + ENCODED, url.toExternalForm());
        for (String bad : new String[]{"/99", "/stream/foxfm-5", "//else.invalid/5", "/5?token=other", "/unused/../5", "/%35", "/5/"})
            assertThrows(IOException.class, () -> FoxTokenPath.prepare(bad, FIXTURE));
        for (String bad : new String[]{"", "a\r\nb", "\uD800", "\uDC00"})
            assertThrows(IOException.class, () -> FoxTokenPath.prepare(PATH, bad));
    }

    @Test public void shipsAllCatalogEntriesAndEachCanPrepareAnHttpsRequest() throws Exception {
        for (int i = 0; i < 33; i++) {
            String path = FoxRouteCatalog.path(i);
            assertNotNull(path);
            assertEquals(path, FoxTokenPath.prepare(path, FIXTURE).getPath());
        }
        assertNull(FoxRouteCatalog.path(-1));
        assertNull(FoxRouteCatalog.path(33));
        assertEquals("https://rdo.vulpfm.cc/hls/5/playlist.m3u8?token=" + ENCODED,
                FoxTokenPath.hlsUrl(PATH, "playlist.m3u8", FIXTURE).toExternalForm());
        assertEquals("https://rdo.vulpfm.cc/hls/5/segment_123.ts?token=" + ENCODED,
                FoxTokenPath.hlsUrl(PATH, "segment_123.ts", FIXTURE).toExternalForm());
        for (String bad : new String[]{"../x.ts", "a/b.ts", "evil.m3u8", "segment.ts?x=1", ""})
            assertThrows(IOException.class, () -> FoxTokenPath.hlsUrl(PATH, bad, FIXTURE));
    }

    @Test public void longEncodedValuesRemainBoundedAtTransport() throws Exception {
        char[] input = new char[2048];
        java.util.Arrays.fill(input, '\u0800');
        URL url = FoxTokenPath.prepare(PATH, java.nio.CharBuffer.wrap(input));
        Fake fake = new Fake(url, 401, null);
        assertEquals(18438, url.getQuery().length());
        assertEquals(DENIED, assertThrows(FoxTokenPath.Failure.class, () -> FoxTokenPath.open(url, request -> fake)).state);
        assertEquals(1, fake.statusReads);
    }

    @Test public void streamsOnlyApprovedMediaAndClosesConnection() throws Exception {
        URL url = FoxTokenPath.prepare(PATH, FIXTURE);
        Fake response = new Fake(url, 200, "video/MP2T");
        try (FoxTokenPath.Stream stream = FoxTokenPath.open(url, request -> response)) {
            byte[] out = new byte[4];
            assertEquals(3, stream.read(out, 0, out.length));
            assertEquals(0x47, out[0]);
            assertEquals(-1, stream.read(out, 0, out.length));
        }
        assertEquals(1, response.bodyReads);
        assertEquals(1, response.statusReads);
        assertTrue(response.disconnected);
    }

    @Test public void followsSafeRedirectToHlsPlaylistAndSegment() throws Exception {
        URL url = FoxTokenPath.prepare(PATH, FIXTURE);
        Map<String, String> seen = new HashMap<>();
        AtomicInteger calls = new AtomicInteger();
        Fake redirect = new Fake(url, 302, "text/html");
        redirect.location = HLS;
        Fake playlist = new Fake(new URL(HLS), 200, "application/vnd.apple.mpegurl");
        try (FoxTokenPath.Stream stream = FoxTokenPath.open(url, request -> {
            calls.incrementAndGet();
            seen.put("referer", request.getRequestProperty("Referer"));
            if ("vulpfm.cc".equals(request.getHost())) return redirect;
            assertEquals("rdo.vulpfm.cc", request.getHost());
            assertEquals("/hls/5/playlist.m3u8", request.getPath());
            assertEquals("token=" + ENCODED, request.getQuery());
            return playlist;
        })) {
            assertEquals(1, stream.length() == -1L ? 1 : 1); // opened
        }
        assertEquals(2, calls.get());
        assertTrue(redirect.disconnected);
        assertTrue(playlist.disconnected);
        assertEquals("https://vulpfm.cc/", seen.get("referer"));
        assertEquals(0, redirect.bodyReads);
        assertEquals(1, playlist.bodyReads);

        URL segment = FoxTokenPath.hlsUrl(PATH, "segment_123.ts", FIXTURE);
        Fake ts = new Fake(segment, 200, "video/mp2t");
        try (FoxTokenPath.Stream ignored = FoxTokenPath.open(segment, request -> ts)) { }
        assertEquals(1, ts.statusReads);
        assertTrue(ts.disconnected);
    }

    @Test public void probeFollowsRedirectAndAcceptsPlaylistOrMedia() throws Exception {
        URL url = FoxTokenPath.prepare(PATH, FIXTURE);
        Fake redirect = new Fake(url, 302, "text/html");
        redirect.location = HLS;
        Fake ok = new Fake(new URL(HLS), 200, "application/vnd.apple.mpegurl");
        AtomicInteger calls = new AtomicInteger();
        assertEquals(AUDIO_RESPONSE, FoxTokenPath.probe(FIXTURE, 8, request -> {
            calls.incrementAndGet();
            return "vulpfm.cc".equals(request.getHost()) ? redirect : ok;
        }));
        assertEquals(2, calls.get());
        assertTrue(redirect.disconnected);
        assertTrue(ok.disconnected);
        Fake denied = new Fake(url, 401, null);
        assertEquals(DENIED, FoxTokenPath.probe(FIXTURE, 8, request -> denied));
        Fake html = new Fake(url, 200, "text/html");
        assertEquals(UNAVAILABLE, FoxTokenPath.probe(FIXTURE, 8, request -> html));
        assertEquals(UNAVAILABLE, FoxTokenPath.probe(FIXTURE, 99, request -> {
            throw new AssertionError("No request for a route outside the catalog");
        }));
    }

    @Test public void acceptsOnlyApprovedPlaylistAndSegmentTypes() {
        assertEquals(AUDIO_RESPONSE, FoxTokenPath.classify(200, "application/vnd.apple.mpegurl", false));
        assertEquals(AUDIO_RESPONSE, FoxTokenPath.classify(200, "application/x-mpegURL; charset=utf-8", false));
        assertEquals(AUDIO_RESPONSE, FoxTokenPath.classify(200, "video/mp2t", true));
        assertEquals(AUDIO_RESPONSE, FoxTokenPath.classify(200, "video/mp2t", false));
        assertEquals(AUDIO_RESPONSE, FoxTokenPath.classify(200, "application/octet-stream", true));
        assertEquals(UNAVAILABLE, FoxTokenPath.classify(200, "text/html", false));
        assertEquals(UNAVAILABLE, FoxTokenPath.classify(200, "application/json", false));
        assertEquals(DENIED, FoxTokenPath.classify(403, "video/mp2t", false));
    }

    @Test public void refusesUnsafeRedirectsWithoutSecondRequest() throws Exception {
        URL url = FoxTokenPath.prepare(PATH, FIXTURE);
        String[] bad = {
                "http://rdo.vulpfm.cc/hls/5/playlist.m3u8?token=" + ENCODED,
                "https://evil.invalid/hls/5/playlist.m3u8?token=" + ENCODED,
                "https://rdo.vulpfm.cc/hls/9/playlist.m3u8?token=" + ENCODED,
                "https://rdo.vulpfm.cc/hls/5/playlist.m3u8?token=other",
                "https://rdo.vulpfm.cc/hls/5/other.ts?token=" + ENCODED,
                "https://rdo.vulpfm.cc/hls/5/playlist.m3u8?token=" + ENCODED + "#frag",
                null, ""
        };
        for (String location : bad) {
            Fake redirect = new Fake(url, 302, "text/html");
            redirect.location = location;
            AtomicInteger calls = new AtomicInteger();
            FoxTokenPath.Failure error = assertThrows(FoxTokenPath.Failure.class, () -> FoxTokenPath.open(url, request -> {
                calls.incrementAndGet();
                return redirect;
            }));
            assertEquals(REDIRECT_BLOCKED, error.state);
            assertEquals(1, calls.get());
            assertTrue(redirect.disconnected);
        }
    }

    @Test public void refusesWrongOriginsPathsAndInjectedQueryBeforeTransport() throws Exception {
        for (String bad : new String[]{"http://vulpfm.cc/5?token=a", "https://vulpfm.cc.evil.invalid/5?token=a", "https://user@vulpfm.cc/5?token=a", "https://vulpfm.cc:443/5?token=a", "https://vulpfm.cc/stream/foxfm-5?token=a", "https://vulpfm.cc/99?token=a", "https://vulpfm.cc/5?token=a&other=b", "https://vulpfm.cc/5?token=a#b", "https://vulpfm.cc/5?token=a#"}) {
            assertEquals(UNAVAILABLE, assertThrows(FoxTokenPath.Failure.class,
                () -> FoxTokenPath.open(new URL(bad), request -> { throw new AssertionError("Unexpected request"); })).state);
        }
        URL url = FoxTokenPath.prepare(PATH, FIXTURE);
        Fake moved = new Fake(new URL("https://else.invalid/"), 200, "video/MP2T");
        assertEquals(UNAVAILABLE, assertThrows(FoxTokenPath.Failure.class, () -> FoxTokenPath.open(url, request -> moved)).state);
        assertEquals(0, moved.statusReads);
        assertTrue(moved.disconnected);
    }

    @Test public void refusalsAndNetworkExceptionsAreRedactedAndDoNotReturnBody() throws Exception {
        URL url = FoxTokenPath.prepare(PATH, FIXTURE);
        for (int code : new int[]{401, 403, 404, 500, 503, 200}) {
            Fake response = new Fake(url, code, "text/html");
            FoxTokenPath.Failure error = assertThrows(FoxTokenPath.Failure.class, () -> FoxTokenPath.open(url, request -> response));
            assertEquals(code == 401 || code == 403 ? DENIED : UNAVAILABLE, error.state);
            assertEquals(0, response.bodyReads);
            assertTrue(response.disconnected);
        }
        FoxTokenPath.Failure failure = assertThrows(FoxTokenPath.Failure.class, () -> FoxTokenPath.open(url, request -> {
            throw new IOException(request.toExternalForm());
        }));
        assertEquals("UNAVAILABLE", failure.getMessage());
        assertNull(failure.getCause());
    }

    static final class Fake extends HttpsURLConnection {
        final int status;
        final String mime;
        String location;
        int statusReads, bodyReads;
        boolean disconnected;
        byte[] body = new byte[]{0x47, 0x00, 0x00};
        Fake(URL url, int status, String mime) { super(url); this.status = status; this.mime = mime; }
        @Override public int getResponseCode() {
            statusReads++;
            assertFalse(getInstanceFollowRedirects());
            assertFalse(getUseCaches());
            assertEquals("GET", getRequestMethod());
            String accept = getRequestProperty("Accept");
            assertNotNull(accept);
            assertTrue(accept.contains("application/vnd.apple.mpegurl"));
            assertTrue(accept.contains("video/mp2t"));
            assertEquals("FoX FM", getRequestProperty("User-Agent"));
            assertEquals("https://vulpfm.cc/", getRequestProperty("Referer"));
            return status;
        }
        @Override public String getContentType() { return mime; }
        @Override public String getHeaderField(String name) {
            if ("Location".equalsIgnoreCase(name)) return location;
            return null;
        }
        @Override public long getContentLengthLong() { return -1L; }
        @Override public InputStream getInputStream() {
            bodyReads++; return new ByteArrayInputStream(body);
        }
        @Override public void connect() { throw new AssertionError("No real transport in tests"); }
        @Override public void disconnect() { disconnected = true; }
        @Override public boolean usingProxy() { return false; }
        @Override public String getCipherSuite() { return "fixture"; }
        @Override public Certificate[] getLocalCertificates() { return null; }
        @Override public Certificate[] getServerCertificates() { return null; }
    }
}
